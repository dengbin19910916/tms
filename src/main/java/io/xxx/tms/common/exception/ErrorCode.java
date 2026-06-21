package io.xxx.tms.common.exception;

import lombok.Getter;

@Getter
public enum ErrorCode {

    PARAM_INVALID       (4001, "参数校验失败"),
    IDEMPOTENT_CONFLICT (4091, "重复请求"),
    STOCK_SHORT         (4092, "库存不足"),
    ORDER_CREATE_FAILED (5001, "订单创建失败");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
