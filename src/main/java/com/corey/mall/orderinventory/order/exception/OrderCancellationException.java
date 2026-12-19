package com.corey.mall.orderinventory.order.exception;

/** 包含稳定错误码与 HTTP 状态的中文订单取消异常。 */
public class OrderCancellationException extends RuntimeException {

    private final String errorCode;
    private final int httpStatus;

    /** 创建订单取消失败异常。 */
    public OrderCancellationException(String errorCode, String message, int httpStatus) {
        super(message);
        this.errorCode = errorCode;
        this.httpStatus = httpStatus;
    }

    /** 返回客户端使用的稳定错误码。 */
    public String getErrorCode() {
        return errorCode;
    }

    /** 返回接口应使用的 HTTP 状态码。 */
    public int getHttpStatus() {
        return httpStatus;
    }
}
