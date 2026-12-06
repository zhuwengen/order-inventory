package com.corey.mall.orderinventory.order.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentCallbackRequest(
        @NotBlank(message = "支付平台不能为空")
        @Size(max = 32, message = "支付平台标识不能超过 32 个字符")
        String paymentPlatform,
        @NotBlank(message = "平台交易号不能为空")
        @Size(max = 128, message = "平台交易号不能超过 128 个字符")
        String platformTransactionNo,
        @NotBlank(message = "订单号不能为空")
        @Size(max = 50, message = "订单号不能超过 50 个字符")
        String orderCode,
        @NotNull(message = "支付金额不能为空")
        @PositiveOrZero(message = "支付金额不能小于零")
        BigDecimal amount,
        @NotBlank(message = "币种不能为空")
        @Size(min = 3, max = 3, message = "币种必须为 3 个字符")
        String currency,
        @NotNull(message = "平台支付时间不能为空")
        LocalDateTime platformPaidAt
) {
}
