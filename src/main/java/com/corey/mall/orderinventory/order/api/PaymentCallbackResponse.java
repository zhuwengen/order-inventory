package com.corey.mall.orderinventory.order.api;

public record PaymentCallbackResponse(String code, String message) {

    /** 创建支付平台可识别的中文受理确认响应。 */
    public static PaymentCallbackResponse acknowledged() {
        return new PaymentCallbackResponse("ACK", "回调已接收");
    }
}
