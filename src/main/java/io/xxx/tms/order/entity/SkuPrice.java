package io.xxx.tms.order.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("sku_price")
public class SkuPrice {

    @TableId
    private Long skuId;

    private BigDecimal price;

    /** 1=在售 0=下架。 */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
