package io.xxx.tms.order.price;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.pulsar.annotation.PulsarListener;
import org.springframework.stereotype.Component;

/**
 * 价格变更事件监听器：收到消息后失效本地 Caffeine 缓存中的对应 skuId。
 *
 * <p><b>跨节点广播原理</b>：Pulsar 中每个 subscriptionName 是一个独立的消费游标，
 * 不同 subscriptionName 会各自收到 topic 的全量消息。因此每节点用独立订阅名
 * （通过 {@code ${random.uuid}} 占位符在启动时解析为唯一值）即可实现"所有节点都收到"。
 *
 * <p>代价：每节点独立订阅会让 Pulsar 服务端为每个节点维护游标，节点数多时需关注 Pulsar 容量。
 * 节点规模较大时可改用 Redis Pub/Sub 或 Pulsar 2.11+ 的 Fanout 订阅类型。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SkuPriceChangedListener {

    private final SkuPriceService skuPriceService;

    @PulsarListener(
            topics = SkuPriceChangedProducer.TOPIC,
            subscriptionName = "sku-price-changed-${random.uuid}"
    )
    public void onMessage(SkuPriceChangedMessage message) {
        log.info("收到价格变更事件 skuId={} newPrice={} changeTime={}",
                message.getSkuId(), message.getNewPrice(), message.getChangeTime());
        skuPriceService.invalidate(message.getSkuId());
    }
}
