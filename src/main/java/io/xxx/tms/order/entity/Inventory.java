package io.xxx.tms.order.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("inventory")
public class Inventory {

    @TableId
    private Long skuId;

    private Long available;

    private Long version;

    private LocalDateTime updateTime;
}
