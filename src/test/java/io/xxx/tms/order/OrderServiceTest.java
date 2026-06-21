package io.xxx.tms.order;

import io.xxx.tms.common.exception.BizException;
import io.xxx.tms.common.exception.ErrorCode;
import io.xxx.tms.order.dto.CreateOrderRequest;
import io.xxx.tms.order.dto.CreateOrderRequest.OrderItemDTO;
import io.xxx.tms.order.entity.Order;
import io.xxx.tms.order.entity.OrderItem;
import io.xxx.tms.order.idempotent.IdempotentService;
import io.xxx.tms.order.inventory.InventoryService;
import io.xxx.tms.order.mapper.OrderItemMapper;
import io.xxx.tms.order.mapper.OrderMapper;
import io.xxx.tms.order.message.OrderMessageProducer;
import io.xxx.tms.order.price.SkuPriceService;
import io.xxx.tms.order.service.impl.OrderServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock IdempotentService idempotentService;
    @Mock InventoryService inventoryService;
    @Mock SkuPriceService skuPriceService;
    @Mock OrderMapper orderMapper;
    @Mock OrderItemMapper orderItemMapper;
    @Mock OrderMessageProducer messageProducer;

    @InjectMocks OrderServiceImpl service;

    private CreateOrderRequest request;

    /** 反查返回的权威价（与请求里的 4999 不同，用于验证覆盖）。 */
    private static final BigDecimal SERVER_PRICE = new BigDecimal("3999.00");

    @BeforeEach
    void setup() {
        OrderItemDTO item = new OrderItemDTO();
        item.setSkuId(1001L);
        item.setSkuName("iPhone");
        item.setQuantity(2);
        // 客户端传入的"篡改价"
        item.setUnitPrice(new BigDecimal("9.99"));

        request = new CreateOrderRequest();
        request.setOrderKey("client-key-001");
        request.setUserId(8888L);
        request.setItems(List.of(item));
        request.setRemark("test");
    }

    /** 默认价格反查 stub：返回 SERVER_PRICE 覆盖客户端价。 */
    private void stubPrice() {
        when(skuPriceService.getPricesBySkuIds(anySet()))
                .thenReturn(Map.of(1001L, SERVER_PRICE));
    }

    @Test
    void 正常下单_用反查价覆盖客户端价_返回orderNo_发消息() {
        when(idempotentService.checkAndMark(anyString(), anyString())).thenReturn(null);
        stubPrice();
        doNothing().when(inventoryService).preDeduct(anyList());
        when(orderMapper.insert(any(Order.class))).thenReturn(1);
        when(orderItemMapper.insert(any(OrderItem.class))).thenReturn(1);

        var resp = service.createOrder(request);

        assertThat(resp.getOrderNo()).isNotBlank();
        // 关键断言：客户端价 9.99 被覆盖为反查价 3999.00
        assertThat(request.getItems().get(0).getUnitPrice()).isEqualByComparingTo(SERVER_PRICE);
        // 库存预扣与落库都应使用覆盖后的价格
        verify(inventoryService, times(1)).preDeduct(argThat(list ->
                list.get(0).getUnitPrice().compareTo(SERVER_PRICE) == 0));
        verify(messageProducer, times(1)).send(any());
    }

    @Test
    void 重复orderKey_抛幂等异常_不反查不扣库存不落库() {
        when(idempotentService.checkAndMark(anyString(), anyString())).thenReturn("existing-order-no");

        assertThatThrownBy(() -> service.createOrder(request))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ErrorCode.IDEMPOTENT_CONFLICT.getCode());

        verify(skuPriceService, never()).getPricesBySkuIds(anySet());
        verify(inventoryService, never()).preDeduct(anyList());
        verify(orderMapper, never()).insert(any(Order.class));
        verify(messageProducer, never()).send(any());
    }

    @Test
    void 商品不存在_抛参数异常_不扣库存不落库() {
        when(idempotentService.checkAndMark(anyString(), anyString())).thenReturn(null);
        when(skuPriceService.getPricesBySkuIds(anySet()))
                .thenThrow(new BizException(ErrorCode.PARAM_INVALID, "商品不存在 skuId=1001"));

        assertThatThrownBy(() -> service.createOrder(request))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ErrorCode.PARAM_INVALID.getCode());

        verify(inventoryService, never()).preDeduct(anyList());
        verify(orderMapper, never()).insert(any(Order.class));
        verify(messageProducer, never()).send(any());
    }

    @Test
    void 库存不足_抛异常_不落库不发消息() {
        when(idempotentService.checkAndMark(anyString(), anyString())).thenReturn(null);
        stubPrice();
        doThrow(new BizException(ErrorCode.STOCK_SHORT, "STOCK_SHORT:1"))
                .when(inventoryService).preDeduct(anyList());

        assertThatThrownBy(() -> service.createOrder(request))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ErrorCode.STOCK_SHORT.getCode());

        verify(orderMapper, never()).insert(any(Order.class));
        verify(messageProducer, never()).send(any());
        // 库存预扣失败本身不需要回滚（Lua 全有或全无）
        verify(inventoryService, never()).rollback(anyList());
    }

    @Test
    void DB落库失败_回滚Redis库存_抛业务异常() {
        when(idempotentService.checkAndMark(anyString(), anyString())).thenReturn(null);
        stubPrice();
        doNothing().when(inventoryService).preDeduct(anyList());
        when(orderMapper.insert(any(Order.class))).thenThrow(new RuntimeException("db down"));

        assertThatThrownBy(() -> service.createOrder(request))
                .isInstanceOf(BizException.class)
                .extracting("code").isEqualTo(ErrorCode.ORDER_CREATE_FAILED.getCode());

        verify(inventoryService, times(1)).rollback(anyList());
        verify(messageProducer, never()).send(any());
    }

    @Test
    void 反查价应批量查询所有skuId() {
        OrderItemDTO item2 = new OrderItemDTO();
        item2.setSkuId(1002L);
        item2.setSkuName("Case");
        item2.setQuantity(1);
        item2.setUnitPrice(new BigDecimal("0.01"));
        request.setItems(List.of(request.getItems().get(0), item2));

        when(idempotentService.checkAndMark(anyString(), anyString())).thenReturn(null);
        when(skuPriceService.getPricesBySkuIds(anySet()))
                .thenReturn(Map.of(1001L, SERVER_PRICE, 1002L, new BigDecimal("49.00")));
        doNothing().when(inventoryService).preDeduct(anyList());
        when(orderMapper.insert(any(Order.class))).thenReturn(1);
        when(orderItemMapper.insert(any(OrderItem.class))).thenReturn(1);

        service.createOrder(request);

        // 验证传入 SkuPriceService 的 skuId 集合包含所有请求项
        verify(skuPriceService, times(1)).getPricesBySkuIds(argThat((Set<Long> s) ->
                s.contains(1001L) && s.contains(1002L) && s.size() == 2));
    }
}
