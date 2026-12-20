package com.corey.mall.orderinventory.order.web;

import com.corey.mall.orderinventory.common.error.ApiErrorResponse;
import com.corey.mall.orderinventory.order.service.StockQueryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** 商品详情页库存展示入口。 */
@RestController
public class StockController {

    private final StockQueryService stock;

    /** 注入库存查询服务，避免接口层依赖 Redis。 */
    public StockController(StockQueryService stock) {
        this.stock = stock;
    }

    /** 区分商品不存在与在售商品的可用量为零。 */
    @GetMapping("/api/skus/{sku}/stock")
    public ResponseEntity<?> getStock(@PathVariable String sku) {
        if (sku.isBlank() || sku.length() > 32) {
            return ResponseEntity.badRequest().body(new ApiErrorResponse("INVALID_SKU", "商品编码长度应为 1 到 32 个字符"));
        }
        var snapshot = stock.find(sku);
        if (snapshot == null) {
            return ResponseEntity.status(404).body(new ApiErrorResponse("SKU_NOT_FOUND", "商品不存在或已下架"));
        }
        return ResponseEntity.ok(snapshot);
    }
}
