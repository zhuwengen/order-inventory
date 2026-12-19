package com.corey.mall.orderinventory.order.exception;

public class InsufficientStockException extends RuntimeException {

    public InsufficientStockException(String sku) {
        super("SKU 可用库存不足：" + sku);
    }
}
