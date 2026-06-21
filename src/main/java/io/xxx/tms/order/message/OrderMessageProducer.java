package io.xxx.tms.order.message;

import io.xxx.tms.order.dto.CreateOrderRequest.OrderItemDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.pulsar.core.PulsarTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderMessageProducer {

    public static final String TOPIC = "order-created";

    private final PulsarTemplate<OrderMessage> pulsarTemplate;

    public void send(OrderMessage message) {
        try {
            pulsarTemplate.send(TOPIC, message);
        } catch (Exception e) {
            // 发送失败仅记日志：不阻塞下单返回。
            // 下游对账可由库存对账 + 定时补偿兜底；消息可靠性如需增强可引入本地消息表。
            log.error("Pulsar 发送失败 orderNo={} topic={}", message.getOrderNo(), TOPIC, e);
        }
    }

    public static OrderMessage from(String orderNo, String orderKey, Long userId,
                                    java.math.BigDecimal totalAmount, java.time.LocalDateTime createTime,
                                    List<OrderItemDTO> items) {
        List<OrderMessage.Item> msgItems = items.stream()
                .map(i -> new OrderMessage.Item(i.getSkuId(), i.getQuantity(), i.getUnitPrice()))
                .toList();
        return new OrderMessage(orderNo, orderKey, userId, totalAmount, createTime, msgItems);
    }
}
