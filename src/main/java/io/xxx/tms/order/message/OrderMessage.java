package io.xxx.tms.order.message;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 订单创建消息，由下单主流程发送，供下游（风控、通知、统计、库存对账）订阅。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderMessage implements Serializable {

    private String orderNo;

    private String orderKey;

    private Long userId;

    private BigDecimal totalAmount;

    private LocalDateTime createTime;

    private List<Item> items;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item implements Serializable {

        private Long skuId;

        private Integer quantity;

        private BigDecimal unitPrice;
    }
}
