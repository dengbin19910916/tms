package io.xxx.tms.order.service.impl;

import cn.hutool.core.util.IdUtil;
import io.xxx.tms.common.exception.BizException;
import io.xxx.tms.common.exception.ErrorCode;
import io.xxx.tms.order.dto.CreateOrderRequest;
import io.xxx.tms.order.dto.CreateOrderRequest.OrderItemDTO;
import io.xxx.tms.order.dto.CreateOrderResponse;
import io.xxx.tms.order.entity.Order;
import io.xxx.tms.order.entity.OrderItem;
import io.xxx.tms.order.idempotent.IdempotentService;
import io.xxx.tms.order.inventory.InventoryService;
import io.xxx.tms.order.mapper.OrderItemMapper;
import io.xxx.tms.order.mapper.OrderMapper;
import io.xxx.tms.order.message.OrderMessage;
import io.xxx.tms.order.message.OrderMessageProducer;
import io.xxx.tms.order.price.SkuPriceService;
import io.xxx.tms.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    /** 订单初始状态：待支付。 */
    private static final int STATUS_PENDING_PAY = 0;

    private final IdempotentService idempotentService;
    private final InventoryService inventoryService;
    private final SkuPriceService skuPriceService;
    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final OrderMessageProducer messageProducer;

    @Override
    public CreateOrderResponse createOrder(CreateOrderRequest request) {
        // 1. 幂等校验：先抢占 orderKey
        String pendingOrderNo = IdUtil.getSnowflakeNextIdStr();
        String existing = idempotentService.checkAndMark(request.getOrderKey(), pendingOrderNo);
        if (existing != null) {
            log.info("命中幂等 orderKey={} existingOrderNo={}", request.getOrderKey(), existing);
            throw new BizException(ErrorCode.IDEMPOTENT_CONFLICT, "orderKey=" + request.getOrderKey());
        }

        // 2. 价格反查：用服务端权威价覆盖客户端传入价（防篡改）
        Map<Long, BigDecimal> serverPrices = skuPriceService.getPricesBySkuIds(
                request.getItems().stream().map(OrderItemDTO::getSkuId).collect(Collectors.toSet()));
        List<OrderItemDTO> pricedItems = request.getItems().stream()
                .map(dto -> {
                    dto.setUnitPrice(serverPrices.get(dto.getSkuId()));
                    return dto;
                })
                .toList();

        // 3. Redis 库存预扣（全有或全无）
        inventoryService.preDeduct(pricedItems);

        // 4. 落库（事务保证 order + items 一致）；失败则回滚 Redis 库存
        String orderNo = pendingOrderNo;
        try {
            orderNo = persistOrder(request, pricedItems, orderNo);
        } catch (RuntimeException e) {
            log.error("订单落库失败 orderNo={} 触发库存回滚", orderNo, e);
            inventoryService.rollback(pricedItems);
            throw new BizException(ErrorCode.ORDER_CREATE_FAILED, e.getMessage());
        }

        // 5. 异步通知下游（发送失败不阻塞返回，由日志 + 对账兜底）
        LocalDateTime createTime = LocalDateTime.now();
        OrderMessage message = OrderMessageProducer.from(
                orderNo, request.getOrderKey(), request.getUserId(),
                calcTotalAmount(pricedItems), createTime, pricedItems);
        messageProducer.send(message);

        return new CreateOrderResponse(orderNo, createTime);
    }

    @Transactional(rollbackFor = Exception.class)
    String persistOrder(CreateOrderRequest request, List<OrderItemDTO> pricedItems, String orderNo) {
        Order order = new Order();
        order.setOrderNo(orderNo);
        order.setOrderKey(request.getOrderKey());
        order.setUserId(request.getUserId());
        order.setTotalAmount(calcTotalAmount(pricedItems));
        order.setStatus(STATUS_PENDING_PAY);
        order.setRemark(request.getRemark());
        orderMapper.insert(order);

        List<OrderItem> items = pricedItems.stream().map(dto -> {
            OrderItem item = new OrderItem();
            item.setOrderNo(orderNo);
            item.setSkuId(dto.getSkuId());
            item.setSkuName(dto.getSkuName());
            item.setQuantity(dto.getQuantity());
            item.setUnitPrice(dto.getUnitPrice());
            item.setSubtotal(dto.getUnitPrice().multiply(BigDecimal.valueOf(dto.getQuantity())));
            return item;
        }).toList();
        items.forEach(orderItemMapper::insert);

        return orderNo;
    }

    private BigDecimal calcTotalAmount(List<OrderItemDTO> items) {
        return items.stream()
                .map(i -> i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
