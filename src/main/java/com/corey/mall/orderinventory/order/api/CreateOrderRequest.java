package com.corey.mall.orderinventory.order.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateOrderRequest(
        @NotBlank(message = "幂等键不能为空")
        @Size(max = 64, message = "幂等键长度不能超过 64 个字符")
        String idempotencyKey,

        @NotBlank(message = "SKU 不能为空")
        @Size(max = 32, message = "SKU 长度不能超过 32 个字符")
        String sku,

        @NotNull(message = "购买数量不能为空")
        @Positive(message = "购买数量必须大于零")
        Integer quantity
) {
}
