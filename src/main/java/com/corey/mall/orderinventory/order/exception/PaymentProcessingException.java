package com.corey.mall.orderinventory.order.exception;

public class PaymentProcessingException extends RuntimeException {

    private final String errorCode;

    /** 创建带稳定错误码和中文提示的支付处理异常。 */
    public PaymentProcessingException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    /** 返回用于持久化及排查的稳定错误码。 */
    public String getErrorCode() {
        return errorCode;
    }
}
