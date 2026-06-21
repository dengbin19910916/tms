package io.xxx.tms.order.price;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.pulsar.core.PulsarTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 价格变更消息生产者。发送到 topic {@code sku-price-changed}。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SkuPriceChangedProducer {

    public static final String TOPIC = "sku-price-changed";

    private final PulsarTemplate<SkuPriceChangedMessage> pulsarTemplate;

    public void send(Long skuId, BigDecimal newPrice) {
        SkuPriceChangedMessage msg = new SkuPriceChangedMessage(skuId, newPrice, LocalDateTime.now());
        try {
            pulsarTemplate.send(TOPIC, msg);
        } catch (Exception e) {
            // 发送失败仅记日志：价格变更已落 DB，缓存最迟在 TTL（60min）后自然失效。
            // 如需强一致，可引入本地消息表或重试队列。
            log.error("价格变更消息发送失败 skuId={} newPrice={} topic={}", skuId, newPrice, TOPIC, e);
        }
    }
}
