-- 订单主表
CREATE TABLE `order` (
  `id`           bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
  `order_no`     varchar(32)   NOT NULL                COMMENT '业务订单号（雪花ID），唯一',
  `order_key`    varchar(64)   NOT NULL                COMMENT '客户端幂等键',
  `user_id`      bigint        NOT NULL                COMMENT '下单用户ID',
  `total_amount` decimal(12,2) NOT NULL                COMMENT '订单总金额',
  `status`       tinyint       NOT NULL DEFAULT 0      COMMENT '0=待支付 1=已支付 2=已取消 3=已退款',
  `remark`       varchar(255)           DEFAULT NULL   COMMENT '备注',
  `create_time`  datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time`  datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_no`  (`order_no`),
  UNIQUE KEY `uk_order_key` (`order_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='订单主表';

-- 订单明细
CREATE TABLE `order_item` (
  `id`           bigint        NOT NULL AUTO_INCREMENT,
  `order_no`     varchar(32)   NOT NULL                COMMENT '关联订单号',
  `sku_id`       bigint        NOT NULL                COMMENT '商品SKU ID',
  `sku_name`     varchar(128)  NOT NULL                COMMENT '冗余商品名（下单时快照）',
  `quantity`     int           NOT NULL                COMMENT '购买数量',
  `unit_price`   decimal(12,2) NOT NULL                COMMENT '下单时单价（快照）',
  `subtotal`     decimal(12,2) NOT NULL                COMMENT '小计 = quantity * unit_price',
  `create_time`  datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_order_no` (`order_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='订单明细';

-- 商品库存（DB 兜底，由异步消费者对账写入）
CREATE TABLE `inventory` (
  `sku_id`       bigint  NOT NULL                    COMMENT '商品SKU ID',
  `available`    bigint  NOT NULL DEFAULT 0          COMMENT '可用库存（DB 兜底）',
  `version`      bigint  NOT NULL DEFAULT 0          COMMENT '乐观锁版本号',
  `update_time`  datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`sku_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商品库存（DB兜底）';
