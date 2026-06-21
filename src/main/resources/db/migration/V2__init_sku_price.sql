-- 商品价格表（服务端反查价的权威来源）
CREATE TABLE `sku_price` (
  `sku_id`      bigint        NOT NULL                COMMENT '商品SKU ID',
  `price`       decimal(12,2) NOT NULL                COMMENT '当前售价（元）',
  `status`      tinyint       NOT NULL DEFAULT 1      COMMENT '1=在售 0=下架',
  `create_time` datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`sku_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商品价格';

-- 造几条测试数据，便于本地联调
INSERT INTO `sku_price` (`sku_id`, `price`, `status`) VALUES
  (1001, 4999.00, 1),
  (1002,  999.00, 1),
  (1003,   29.90, 1);
