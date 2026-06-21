package io.xxx.tms.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单主表实体，对应数据库 {@code order} 表（表名加反引号转义，避免与 SQL 保留字冲突）。
 *
 * <p><b>业务定位</b>：记录一笔下单交易的聚合信息，包括订单号、下单用户、总金额、订单状态等。
 * 一笔订单对应 N 条明细，明细保存在 {@link OrderItem} 表，通过 {@link #orderNo} 关联。
 *
 * <p><b>创建时机</b>：由 {@code io.xxx.tms.order.service.impl.OrderServiceImpl#createOrder}
 * 在 Redis 库存预扣成功后、事务内插入。初始状态为 {@link #STATUS_PENDING_PAY}（待支付）。
 *
 * <p><b>幂等保证</b>：{@link #orderNo} 与 {@link #orderKey} 均有 DB 唯一索引，
 * 配合 Redis SETNX 形成三重防重，避免高 TPS 下重复下单。
 *
 * <p><b>状态机</b>：{@code 0=待支付} → 支付成功 → {@code 1=已支付}；
 * 用户取消或超时 → {@code 2=已取消}；支付后退款 → {@code 3=已退款}。
 * 当前实现仅涉及创建（进入待支付），状态流转接口后续补充。
 */
@Data
@TableName("`order`")
public class Order {

    /** 订单状态：待支付（初始态，下单成功即为此状态）。 */
    public static final int STATUS_PENDING_PAY = 0;

    /** 订单状态：已支付。 */
    public static final int STATUS_PAID = 1;

    /** 订单状态：已取消（用户主动取消或超时未支付）。 */
    public static final int STATUS_CANCELLED = 2;

    /** 订单状态：已退款（支付后发起退款并成功）。 */
    public static final int STATUS_REFUNDED = 3;

    /**
     * 自增主键，DB 层生成，无业务含义。
     * <p>对外不暴露，外部应使用 {@link #orderNo} 作为订单标识。
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 业务订单号，雪花 ID（由 {@code cn.hutool.core.util.IdUtil.getSnowflakeNextIdStr()} 生成）。
     * <p>全局唯一，是对外暴露的订单标识；DB 上有 {@code uk_order_no} 唯一索引兜底幂等。
     * <p>采用雪花 ID 而非 DB 自增，避免暴露下单量级，且支持分布式生成。
     */
    private String orderNo;

    /**
     * 客户端传入的幂等键，长度上限 64 字符（建议 UUID）。
     * <p>同一 {@code orderKey} 在 24h 内只允许下单一次：
     * <ul>
     *   <li>Redis {@code order:idempotent:{orderKey}} SETNX 抢占（TTL 24h，快速防重）</li>
     *   <li>DB {@code uk_order_key} 唯一索引兜底（Redis 失效后仍能防重）</li>
     * </ul>
     * <p>客户端重试下单时应携带相同的 {@code orderKey}，服务端命中幂等后返回原 orderNo。
     */
    private String orderKey;

    /**
     * 下单用户 ID，由请求体传入，当前不做反查校验（生产应结合登录态校验）。
     */
    private Long userId;

    /**
     * 订单总金额（单位：元，精度 2 位小数）。
     * <p>等于所有明细 {@link OrderItem#getSubtotal()} 之和，在 {@code OrderServiceImpl#calcTotalAmount} 计算。
     * <p>金额基于服务端反查价（{@code SkuPriceService}）覆盖后的单价计算，防止客户端篡改。
     */
    private BigDecimal totalAmount;

    /**
     * 订单状态，取值见本类 {@code STATUS_*} 常量。
     * <p>DB 默认 0（待支付），由业务层在状态流转时更新。
     */
    private Integer status;

    /**
     * 备注，由下单请求 {@code CreateOrderRequest.remark} 传入，可为空，长度上限 255 字符。
     */
    private String remark;

    /**
     * 创建时间，DB 默认 {@code CURRENT_TIMESTAMP}，插入时无需赋值。
     */
    private LocalDateTime createTime;

    /**
     * 更新时间，DB 默认 {@code CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP}，每次更新自动刷新。
     */
    private LocalDateTime updateTime;
}
