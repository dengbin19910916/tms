package io.xxx.tms.order.inventory;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.xxx.tms.order.entity.OrderItem;
import io.xxx.tms.order.mapper.InventoryMapper;
import io.xxx.tms.order.mapper.OrderItemMapper;
import io.xxx.tms.order.message.OrderMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.pulsar.annotation.PulsarListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 异步对账消费者：把 Redis 已扣减的库存量写回 DB inventory 表（乐观锁更新）。
 *
 * <p>订阅 {@code order-created}，与 Redis 预扣保持最终一致。
 * 若 DB inventory 不存在对应 skuId，则该 SKU 跳过（由离线任务补齐初始库存）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InventoryReconcileConsumer {

    private final OrderItemMapper orderItemMapper;
    private final InventoryMapper inventoryMapper;

    @PulsarListener(topics = "order-created", subscriptionName = "inventory-reconcile")
    public void onMessage(OrderMessage message) {
        try {
            // 从 DB 拉订单明细，确保对账基于落库数据
            List<OrderItem> items = orderItemMapper.selectList(
                    new LambdaQueryWrapper<OrderItem>().eq(OrderItem::getOrderNo, message.getOrderNo()));
            if (items.isEmpty()) {
                log.warn("对账跳过：订单明细为空 orderNo={}", message.getOrderNo());
                return;
            }

            // 按 skuId 聚合扣减量
            Map<Long, Integer> deductBySku = items.stream()
                    .collect(Collectors.groupingBy(OrderItem::getSkuId,
                            Collectors.summingInt(OrderItem::getQuantity)));

            int updated = inventoryMapper.reconcileInventory(deductBySku);
            log.info("库存对账完成 orderNo={} skuCount={} rowsUpdated={}",
                    message.getOrderNo(), deductBySku.size(), updated);
        } catch (Exception e) {
            log.error("库存对账失败 orderNo={}", message.getOrderNo(), e);
            // 抛出让 Pulsar 重试
            throw new RuntimeException(e);
        }
    }
}
