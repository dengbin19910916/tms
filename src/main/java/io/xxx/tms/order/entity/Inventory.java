package io.xxx.tms.order.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 商品库存实体，对应数据库 {@code inventory} 表。
 *
 * <p><b>业务定位</b>：DB 层库存兜底表，仅在异步对账场景被写入，不参与同步下单链路。
 *
 * <p><b>与 Redis 库存的关系</b>：
 * <ul>
 *   <li>同步下单链路使用 Redis {@code stock:goods:{skuId}} 做 Lua 原子预扣，保证高 TPS</li>
 *   <li>下单成功后发送 Pulsar 消息，由 {@code InventoryReconcileConsumer} 异步消费，
 *       把 Redis 已扣减量通过乐观锁写回本表，保证最终一致</li>
 *   <li>Redis 故障或缓存丢失时，本表是库存的权威数据源，用于恢复 Redis 初始值</li>
 * </ul>
 *
 * <p><b>乐观锁</b>：{@link #version} 字段配合 {@code WHERE available >= qty} 条件更新，
 * 避免并发对账导致超扣。对账失败（行不存在或余量不足）时跳过，由离线任务补齐。
 *
 * <p><b>初始化</b>：本表不随下单流程创建，需由商品上架流程预先插入初始库存行。
 * 若对账时发现行不存在，消费者会跳过并打日志，不抛异常。
 */
@Data
@TableName("inventory")
public class Inventory {

    /**
     * 商品 SKU ID，主键，与 {@code SkuPrice.skuId} 对应。
     * <p>非自增，由商品上架流程指定。
     */
    @TableId
    private Long skuId;

    /**
     * 可用库存数量（DB 兜底值），单位：件。
     * <p>异步对账时通过 {@code UPDATE inventory SET available = available - ? WHERE available >= ?}
     * 扣减，保证不超扣。
     * <p>注意：此值可能与 Redis 实时库存存在延迟差异（对账窗口内），不是强实时。
     */
    private Long available;

    /**
     * 乐观锁版本号，每次扣减自增 1。
     * <p>对账更新 SQL：{@code UPDATE ... SET available = available - ?, version = version + 1
     * WHERE sku_id = ? AND available >= ?}，并发安全。
     */
    private Long version;

    /**
     * 更新时间，DB 默认 {@code CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP}，
     * 每次对账扣减自动刷新，便于监控对账延迟。
     */
    private LocalDateTime updateTime;
}
