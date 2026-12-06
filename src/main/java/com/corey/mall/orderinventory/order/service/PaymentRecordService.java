package com.corey.mall.orderinventory.order.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.corey.mall.orderinventory.order.api.PaymentCallbackRequest;
import com.corey.mall.orderinventory.order.persistence.entity.PaymentEntity;
import com.corey.mall.orderinventory.order.persistence.mapper.PaymentMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class PaymentRecordService {

    private final PaymentMapper paymentMapper;

    public PaymentRecordService(PaymentMapper paymentMapper) {
        this.paymentMapper = paymentMapper;
    }

    @Transactional
    /** 将平台确认成功的支付事实以“处理中”状态独立持久化。 */
    public PaymentEntity recordSuccessfulCallback(PaymentCallbackRequest request) {
        PaymentEntity payment = new PaymentEntity();
        payment.setOrderCode(request.orderCode());
        payment.setPaymentPlatform(request.paymentPlatform().trim().toUpperCase());
        payment.setPlatformTransactionNo(request.platformTransactionNo().trim());
        payment.setPaymentAmount(request.amount());
        payment.setCurrency(request.currency().trim().toUpperCase());
        payment.setPlatformPaidAt(request.platformPaidAt());
        payment.setProcessStatus("PROCESSING");
        payment.setAttemptCount(0);
        paymentMapper.insert(payment);
        return payment;
    }

    /** 按平台及平台交易号查询已有支付记录。 */
    public Optional<PaymentEntity> findByPlatformTransaction(String platform, String transactionNo) {
        return Optional.ofNullable(paymentMapper.selectOne(new LambdaQueryWrapper<PaymentEntity>()
                .eq(PaymentEntity::getPaymentPlatform, platform.trim().toUpperCase())
                .eq(PaymentEntity::getPlatformTransactionNo, transactionNo.trim())));
    }

    @Transactional
    /** 在订单与库存事务提交后，独立标记支付处理完成。 */
    public void markCompleted(Long paymentId) {
        paymentMapper.markCompleted(paymentId, LocalDateTime.now());
    }

    @Transactional
    /** 独立记录本地处理失败及转人工原因。 */
    public void markManualRequired(Long paymentId, String errorCode, String errorMessage) {
        paymentMapper.markManualRequired(paymentId, LocalDateTime.now(), errorCode, errorMessage);
    }
}
