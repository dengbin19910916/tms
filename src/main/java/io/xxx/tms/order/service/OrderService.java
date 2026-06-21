package io.xxx.tms.order.service;

import io.xxx.tms.order.dto.CreateOrderRequest;
import io.xxx.tms.order.dto.CreateOrderResponse;

public interface OrderService {

    CreateOrderResponse createOrder(CreateOrderRequest request);
}
