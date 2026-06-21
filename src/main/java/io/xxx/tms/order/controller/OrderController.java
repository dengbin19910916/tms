package io.xxx.tms.order.controller;

import io.xxx.tms.common.api.ApiResult;
import io.xxx.tms.order.dto.CreateOrderRequest;
import io.xxx.tms.order.dto.CreateOrderResponse;
import io.xxx.tms.order.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @PostMapping
    public ApiResult<CreateOrderResponse> createOrder(@Valid @RequestBody CreateOrderRequest request) {
        return ApiResult.success(orderService.createOrder(request));
    }
}
