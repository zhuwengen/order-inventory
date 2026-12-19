package com.corey.mall.orderinventory.order.service;

import com.corey.mall.orderinventory.order.api.PaymentCallbackRequest;
import com.corey.mall.orderinventory.order.api.PaymentCallbackResponse;
import com.corey.mall.orderinventory.order.exception.PaymentProcessingException;
import com.corey.mall.orderinventory.order.persistence.entity.PaymentEntity;
import com.corey.mall.orderinventory.common.logging.LogPrintUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
public class PaymentCallbackService {

    private static final Logger log = LoggerFactory.getLogger(PaymentCallbackService.class);

    private final PaymentRecordService paymentRecordService;
    private final OrderPaymentTransactionService orderPaymentTransactionService;

    public PaymentCallbackService(PaymentRecordService paymentRecordService,
                                  OrderPaymentTransactionService orderPaymentTransactionService) {
        this.paymentRecordService = paymentRecordService;
        this.orderPaymentTransactionService = orderPaymentTransactionService;
    }

    /** 持久化支付成功事实，执行本地订单事务，并对重复通知进行幂等确认。 */
    public PaymentCallbackResponse receiveSuccessfulCallback(PaymentCallbackRequest request) {
        PaymentEntity payment;
        try {
            payment = paymentRecordService.recordSuccessfulCallback(request);
        } catch (DuplicateKeyException duplicate) {
            PaymentEntity existing = paymentRecordService.findByPlatformTransaction(
                    request.paymentPlatform(), request.platformTransactionNo()).orElseThrow(() -> duplicate);
            if (!"PROCESSING".equals(existing.getProcessStatus())) {
                return PaymentCallbackResponse.acknowledged();
            }
            payment = existing;
        }

        try {
            orderPaymentTransactionService.applyPayment(payment.getId());
        } catch (RuntimeException exception) {
            try {
                paymentRecordService.markManualRequired(payment.getId(), errorCode(exception), safeMessage(exception));
            } catch (RuntimeException stateUpdateFailure) {
                LogPrintUtil.error(log, "支付回调-人工状态更新失败", stateUpdateFailure,
                        "支付记录 {} 的处理状态仍未更新", payment.getId());
            }
            LogPrintUtil.error(log, "支付回调-转人工处理", exception,
                    "支付记录 {} 本地处理失败，已转人工处理", payment.getId());
            return PaymentCallbackResponse.acknowledged();
        }

        try {
            paymentRecordService.markCompleted(payment.getId());
        } catch (RuntimeException statusUpdateFailure) {
            // 订单与库存事务已经提交；保留处理中状态，避免重复扣减库存，后续由恢复流程核对订单支付关联。
            LogPrintUtil.error(log, "支付回调-完成状态更新失败", statusUpdateFailure,
                    "支付记录 {} 已完成业务更新，但完成状态未能保存", payment.getId());
        }
        return PaymentCallbackResponse.acknowledged();
    }

    /** 获取本地支付处理失败时写入记录的稳定错误码。 */
    private static String errorCode(RuntimeException exception) {
        return exception instanceof PaymentProcessingException paymentException
                ? paymentException.getErrorCode() : "LOCAL_PROCESSING_ERROR";
    }

    /** 生成非空且不超过 500 个字符的中文失败摘要。 */
    private static String safeMessage(RuntimeException exception) {
        String message = exception instanceof PaymentProcessingException
                ? exception.getMessage() : "本地支付处理异常";
        if (message == null || message.isBlank()) {
            return "本地支付处理异常";
        }
        return message.length() <= 500 ? message : message.substring(0, 500);
    }
}
