package com.corey.mall.orderinventory.order.web;

import com.corey.mall.orderinventory.order.api.PaymentCallbackRequest;
import com.corey.mall.orderinventory.order.api.PaymentCallbackResponse;
import com.corey.mall.orderinventory.order.service.PaymentCallbackService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
public class PaymentCallbackController {

    private final PaymentCallbackService paymentCallbackService;

    public PaymentCallbackController(PaymentCallbackService paymentCallbackService) {
        this.paymentCallbackService = paymentCallbackService;
    }

    /** 接收支付成功通知，并在支付事实持久化后向调用方确认受理。 */
    @PostMapping(value = "/callback", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public PaymentCallbackResponse receiveCallback(@Valid @RequestBody PaymentCallbackRequest request) {
        return paymentCallbackService.receiveSuccessfulCallback(request);
    }
}
