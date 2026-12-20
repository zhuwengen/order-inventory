package com.corey.mall.orderinventory.order.api;

/**
 * 详情页可用库存快照，不构成购买承诺。
 * @param sku 商品编码
 * @param availableQty 当前展示的可用件数
 */
public record StockResponse(String sku, long availableQty) {
}
