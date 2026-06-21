package io.xxx.tms.order.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class CreateOrderResponse {

    private String orderNo;

    private LocalDateTime createTime;
}
