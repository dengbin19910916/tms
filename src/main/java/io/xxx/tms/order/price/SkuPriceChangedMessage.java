package io.xxx.tms.order.price;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商品价格变更消息。
 *
 * <p>本服务既是生产者（{@link SkuPriceController} 改价时发送）也是消费者
 * （{@link SkuPriceChangedListener} 订阅后失效本地缓存）。
 * 跨节点广播依赖 Pulsar 的 Failover 或 Shared 订阅模式；若需要所有节点都收到，
 * 应使用 Exclusive/Failover 之外的模式 —— 见监听器注释。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SkuPriceChangedMessage implements Serializable {

    private Long skuId;

    private BigDecimal newPrice;

    private LocalDateTime changeTime;
}
