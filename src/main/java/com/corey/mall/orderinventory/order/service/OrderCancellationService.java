package com.corey.mall.orderinventory.order.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.corey.mall.orderinventory.order.api.CancelOrderResponse;
import com.corey.mall.orderinventory.order.exception.OrderCancellationException;
import com.corey.mall.orderinventory.order.persistence.entity.OrderEntity;
import com.corey.mall.orderinventory.order.persistence.entity.OrderItemEntity;
import com.corey.mall.orderinventory.order.persistence.mapper.OrderItemMapper;
import com.corey.mall.orderinventory.order.persistence.mapper.OrderMapper;
import com.corey.mall.orderinventory.order.persistence.mapper.SkuMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 处理待支付订单取消及库存释放。 */
@Service
public class OrderCancellationService {

    private static final int PENDING_PAYMENT = 0;
    private static final int PAID = 1;
    private static final int CANCELLED = 2;
    private static final int NOT_DELETED = 0;

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final SkuMapper skuMapper;
    private final ApplicationEventPublisher events;

    /** 注入订单、订单明细和库存数据访问对象。 */
    public OrderCancellationService(OrderMapper orderMapper, OrderItemMapper orderItemMapper,
                                    SkuMapper skuMapper, ApplicationEventPublisher events) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.skuMapper = skuMapper;
        this.events = events;
    }

    /** 锁定订单后取消待支付订单，并在同一事务中释放全部明细库存。 */
    @Transactional
    public CancelOrderResponse cancel(String orderCode) {
        OrderEntity order = orderMapper.selectByOrderCodeForUpdate(orderCode);
        if (order == null || !Integer.valueOf(NOT_DELETED).equals(order.getDeleteFlag())) {
            throw new OrderCancellationException("ORDER_NOT_FOUND", "订单不存在", 404);
        }
        if (Integer.valueOf(CANCELLED).equals(order.getOrderStatus())) {
            return new CancelOrderResponse(orderCode, "CANCELLED");
        }
        if (Integer.valueOf(PAID).equals(order.getOrderStatus())) {
            throw new OrderCancellationException("ORDER_ALREADY_PAID", "订单已支付，不能取消", 409);
        }
        if (!Integer.valueOf(PENDING_PAYMENT).equals(order.getOrderStatus())) {
            throw new OrderCancellationException("ORDER_NOT_CANCELLABLE", "订单当前状态不可取消", 409);
        }

        List<OrderItemEntity> items = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItemEntity>()
                .eq(OrderItemEntity::getOrderCode, orderCode)
                .eq(OrderItemEntity::getDeleteFlag, NOT_DELETED));
        if (items.isEmpty()) {
            throw new OrderCancellationException("ORDER_ITEMS_NOT_FOUND", "订单明细不存在，无法释放库存", 500);
        }

        if (orderMapper.markCancelled(orderCode) != 1) {
            throw new OrderCancellationException("ORDER_STATE_CHANGED", "订单状态已变化，请重试", 409);
        }
        for (OrderItemEntity item : items) {
            if (skuMapper.releaseFrozenQuantity(item.getSku(), item.getQuantity()) != 1) {
                throw new OrderCancellationException("FROZEN_STOCK_MISMATCH", "冻结库存不足，无法取消订单", 500);
            }
            events.publishEvent(new AvailableStockChanged(item.getSku()));
        }
        return new CancelOrderResponse(orderCode, "CANCELLED");
    }
}
