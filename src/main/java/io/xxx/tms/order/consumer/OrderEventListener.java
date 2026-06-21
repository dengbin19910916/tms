package io.xxx.tms.order.consumer;

import io.xxx.tms.order.message.OrderMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.pulsar.annotation.PulsarListener;
import org.springframework.stereotype.Component;

/**
 * 订单事件下游监听器占位：风控、通知、统计等后续在此扩展。
 */
@Slf4j
@Component
public class OrderEventListener {

    @PulsarListener(topics = "order-created", subscriptionName = "order-event-listener")
    public void onMessage(OrderMessage message) {
        log.info("收到订单事件 orderNo={} userId={} items={}",
                message.getOrderNo(), message.getUserId(), message.getItems());
        // TODO: 风控/通知/统计等下游逻辑
    }
}
