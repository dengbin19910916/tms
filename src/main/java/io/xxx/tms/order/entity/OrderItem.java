package io.xxx.tms.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单明细实体，对应数据库 {@code order_item} 表。
 *
 * <p><b>业务定位</b>：记录一笔订单中单个 SKU 的购买信息（商品、数量、单价、小计）。
 * 一笔订单（{@link Order}）对应 N 条明细，通过 {@link #orderNo} 关联。
 *
 * <p><b>创建时机</b>：由 {@code io.xxx.tms.order.service.impl.OrderServiceImpl#persistOrder}
 * 在订单主表插入后、同一事务内批量插入。当前实现逐条插入，高 TPS 场景可优化为批量插入。
 *
 * <p><b>价格快照</b>：{@link #unitPrice} 与 {@link #skuName} 都是下单时刻的快照，
 * 即使后续商品改价或改名，历史订单明细不受影响，保证账单可追溯。
 *
 * <p><b>索引</b>：{@code idx_order_no(order_no)} 支持按订单号查询明细；
 * 不在 {@code sku_id} 建索引，按 SKU 维度的统计走异步对账或离线任务。
 */
@Data
@TableName("order_item")
public class OrderItem {

    /**
     * 自增主键，DB 层生成，无业务含义。
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 关联订单号，对应 {@link Order#getOrderNo()}，非外键约束（性能考虑），由应用层保证一致性。
     */
    private String orderNo;

    /**
     * 商品 SKU ID，与 {@code SkuPrice} / {@code Inventory} 的 {@code skuId} 对应。
     */
    private Long skuId;

    /**
     * 商品名称快照，下单时刻从请求或商品中心获取并冗余存储。
     * <p>冗余目的：历史订单展示时不依赖商品中心实时数据，避免商品下架后无法查看订单详情。
     */
    private String skuName;

    /**
     * 购买数量，正整数（请求层 {@code @Min(1)} 校验）。
     */
    private Integer quantity;

    /**
     * 下单时单价快照（单位：元，精度 2 位小数）。
     * <p>来源：服务端 {@code SkuPriceService} 反查覆盖后的价格，非客户端传入价，防篡改。
     * <p>与 {@link #quantity} 相乘得到 {@link #subtotal}。
     */
    private BigDecimal unitPrice;

    /**
     * 小计金额（单位：元）= {@link #unitPrice} × {@link #quantity}，由 {@code OrderServiceImpl} 计算。
     * <p>冗余存储避免后续重复计算，且作为对账依据。
     */
    private BigDecimal subtotal;

    /**
     * 创建时间，DB 默认 {@code CURRENT_TIMESTAMP}。
     */
    private LocalDateTime createTime;
}
