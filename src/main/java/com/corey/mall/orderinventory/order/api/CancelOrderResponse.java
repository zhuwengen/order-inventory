package com.corey.mall.orderinventory.order.api;

/** 订单取消接口的结果。 */
public record CancelOrderResponse(String orderCode, String orderStatus) {
}
