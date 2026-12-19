package com.corey.mall.orderinventory.order.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.corey.mall.orderinventory.order.exception.PaymentProcessingException;
import com.corey.mall.orderinventory.order.persistence.entity.OrderEntity;
import com.corey.mall.orderinventory.order.persistence.entity.OrderItemEntity;
import com.corey.mall.orderinventory.order.persistence.entity.PaymentEntity;
import com.corey.mall.orderinventory.order.persistence.mapper.OrderItemMapper;
import com.corey.mall.orderinventory.order.persistence.mapper.OrderMapper;
import com.corey.mall.orderinventory.order.persistence.mapper.PaymentMapper;
import com.corey.mall.orderinventory.order.persistence.mapper.SkuMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class OrderPaymentTransactionService {

    private static final int PENDING_PAYMENT = 0;
    private static final int PAID = 1;
    private static final int NOT_DELETED = 0;

    private final PaymentMapper paymentMapper;
    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final SkuMapper skuMapper;

    public OrderPaymentTransactionService(PaymentMapper paymentMapper, OrderMapper orderMapper,
                                          OrderItemMapper orderItemMapper, SkuMapper skuMapper) {
        this.paymentMapper = paymentMapper;
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.skuMapper = skuMapper;
    }

    /** 在单一本地事务中推进订单状态，并将明细对应的冻结库存转为已消耗。 */
    @Transactional
    public void applyPayment(Long paymentId) {
        PaymentEntity payment = paymentMapper.selectById(paymentId);
        if (payment == null) {
            throw new PaymentProcessingException("PAYMENT_RECORD_NOT_FOUND", "支付记录不存在");
        }

        OrderEntity order = orderMapper.selectByOrderCodeForUpdate(payment.getOrderCode());
        if (order == null || !Integer.valueOf(NOT_DELETED).equals(order.getDeleteFlag())) {
            throw new PaymentProcessingException("ORDER_NOT_FOUND", "订单不存在");
        }
        if (order.getPayPrice().compareTo(payment.getPaymentAmount()) != 0
                || !"CNY".equals(payment.getCurrency())) {
            throw new PaymentProcessingException("PAYMENT_AMOUNT_MISMATCH", "支付金额或币种与订单不符");
        }

        if (Integer.valueOf(PAID).equals(order.getOrderStatus())) {
            if (paymentId.equals(order.getPaymentId())) {
                return;
            }
            throw new PaymentProcessingException("ORDER_ALREADY_PAID", "订单已由另一笔支付完成");
        }
        if (!Integer.valueOf(PENDING_PAYMENT).equals(order.getOrderStatus())) {
            throw new PaymentProcessingException("ORDER_NOT_PAYABLE", "订单当前状态不可支付");
        }

        List<OrderItemEntity> items = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItemEntity>()
                .eq(OrderItemEntity::getOrderCode, payment.getOrderCode())
                .eq(OrderItemEntity::getDeleteFlag, NOT_DELETED));
        if (items.isEmpty()) {
            throw new PaymentProcessingException("ORDER_ITEMS_NOT_FOUND", "订单明细不存在");
        }

        int updatedRows = orderMapper.markPaid(payment.getOrderCode(), paymentId, payment.getPlatformPaidAt());
        if (updatedRows != 1) {
            throw new PaymentProcessingException("ORDER_STATE_CHANGED", "订单状态已变化");
        }

        for (OrderItemEntity item : items) {
            int consumedRows = skuMapper.consumeFrozenQuantity(item.getSku(), item.getQuantity());
            if (consumedRows != 1) {
                throw new PaymentProcessingException("FROZEN_STOCK_MISMATCH", "冻结库存不足，无法完成支付");
            }
        }
    }
}
