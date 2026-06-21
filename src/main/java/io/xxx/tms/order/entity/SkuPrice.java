package io.xxx.tms.order.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商品价格实体，对应数据库 {@code sku_price} 表。
 *
 * <p><b>业务定位</b>：商品当前售价的权威数据源，供下单时反查覆盖客户端传入价，防止篡改。
 *
 * <p><b>使用链路</b>：
 * <ul>
 *   <li>下单时：{@code SkuPriceService#getPricesBySkuIds} 批量反查价格，Caffeine 缓存 60min</li>
 *   <li>改价时：{@code SkuPriceService#changePrice} 更新本表，并发 Pulsar 事件广播失效所有节点缓存</li>
 *   <li>缓存失效后：下次反查回源本表，保证价格一致性</li>
 * </ul>
 *
 * <p><b>高 TPS 考量</b>：本表仅在下单缓存 miss 或改价时被访问，热数据全部走 Caffeine 本地缓存，
 * 正常高 TPS 下单链路零 DB 压力。
 *
 * <p><b>与订单明细的关系</b>：下单时从本表读取的价格会快照到 {@link OrderItem#getUnitPrice()}，
 * 之后本表价格变更不影响历史订单；本表只影响后续新下单的价格反查。
 */
@Data
@TableName("sku_price")
public class SkuPrice {

    /**
     * 商品 SKU ID，主键，与 {@code Inventory.skuId} / {@code OrderItem.skuId} 对应。
     * <p>非自增，由商品上架流程指定。
     */
    @TableId
    private Long skuId;

    /**
     * 当前售价（单位：元，精度 2 位小数）。
     * <p>由 {@code SkuPriceService#changePrice} 在事务内更新，更新后发 Pulsar 事件失效缓存。
     * <p>下单反查时若商品 {@link #status} 非 {@link #STATUS_ON_SALE}，会抛"商品已下架"异常。
     */
    private BigDecimal price;

    /**
     * 商品上下架状态。
     * <ul>
     *   <li>{@link #STATUS_ON_SALE}（1）= 在售，可下单</li>
     *   <li>{@link #STATUS_OFF_SHELF}（0）= 下架，下单时抛"商品已下架"异常</li>
     * </ul>
     */
    private Integer status;

    /** 在售状态常量。 */
    public static final int STATUS_ON_SALE = 1;

    /** 下架状态常量。 */
    public static final int STATUS_OFF_SHELF = 0;

    /**
     * 创建时间，DB 默认 {@code CURRENT_TIMESTAMP}，商品首次录入价格时生成。
     */
    private LocalDateTime createTime;

    /**
     * 更新时间，DB 默认 {@code CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP}，
     * 每次改价自动刷新，便于监控价格变更时效。
     */
    private LocalDateTime updateTime;
}
