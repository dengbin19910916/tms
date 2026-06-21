package io.xxx.tms.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class CreateOrderRequest {

    @NotBlank
    @Size(max = 64)
    private String orderKey;

    @NotNull
    private Long userId;

    @NotEmpty
    @Valid
    private List<OrderItemDTO> items;

    @Size(max = 255)
    private String remark;

    @Data
    public static class OrderItemDTO {

        @NotNull
        private Long skuId;

        @NotBlank
        @Size(max = 128)
        private String skuName;

        @NotNull
        @Min(1)
        private Integer quantity;

        @NotNull
        @DecimalMin("0.00")
        private BigDecimal unitPrice;
    }
}
