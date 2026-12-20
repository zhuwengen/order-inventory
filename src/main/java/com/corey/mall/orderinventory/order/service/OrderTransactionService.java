package com.corey.mall.orderinventory.order.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.corey.mall.orderinventory.order.api.CreateOrderRequest;
import com.corey.mall.orderinventory.order.api.CreateOrderResponse;
import com.corey.mall.orderinventory.order.exception.IdempotencyKeyConflictException;
import com.corey.mall.orderinventory.order.exception.InsufficientStockException;
import com.corey.mall.orderinventory.order.persistence.entity.OrderEntity;
import com.corey.mall.orderinventory.order.persistence.entity.OrderItemEntity;
import com.corey.mall.orderinventory.order.persistence.entity.SkuEntity;
import com.corey.mall.orderinventory.order.persistence.mapper.OrderItemMapper;
import com.corey.mall.orderinventory.order.persistence.mapper.OrderMapper;
import com.corey.mall.orderinventory.order.persistence.mapper.SkuMapper;
import com.corey.mall.orderinventory.order.support.InventoryLockFaultInjector;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

@Service
class OrderTransactionService {

    private static final int PENDING_PAYMENT = 0;
    private static final String PENDING_PAYMENT_STATUS = "PENDING_PAYMENT";
    private static final int NOT_DELETED = 0;

    private final SkuMapper skuMapper;
    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final InventoryLockFaultInjector inventoryLockFaultInjector;
    private final ApplicationEventPublisher events;

    /** 注入订单事务所需组件，库存事件由监听器在事务提交后处理。 */
    OrderTransactionService(
            SkuMapper skuMapper,
            OrderMapper orderMapper,
            OrderItemMapper orderItemMapper,
            InventoryLockFaultInjector inventoryLockFaultInjector,
            ApplicationEventPublisher events) {
        this.skuMapper = skuMapper;
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.inventoryLockFaultInjector = inventoryLockFaultInjector;
        this.events = events;
    }

    /** 仅在幂等键未使用时返回空。已使用的键必须对应相同的 SKU 和购买数量。 */
    Optional<CreateOrderResponse> findReplayableOrder(CreateOrderRequest request) {
        // 幂等键受数据库全局唯一索引约束，因此回读不能排除软删除订单，否则重复请求会触发重复键异常。
        OrderEntity order = orderMapper.selectOne(new LambdaQueryWrapper<OrderEntity>()
                .eq(OrderEntity::getIdempotencyKey, request.idempotencyKey()));
        if (order == null) {
            return Optional.empty();
        }

        // 当前每单只有一条明细，按下单时的快照校验，SKU 比较规则与库存查询一致。
        boolean matches = orderItemMapper.exists(new LambdaQueryWrapper<OrderItemEntity>()
                .eq(OrderItemEntity::getOrderCode, order.getOrderCode())
                .eq(OrderItemEntity::getSku, request.sku())
                .eq(OrderItemEntity::getQuantity, request.quantity()));
        if (!matches) {
            throw new IdempotencyKeyConflictException();
        }
        return Optional.of(new CreateOrderResponse(order.getOrderCode(), toOrderStatus(order.getOrderStatus())));
    }

    /** 在冻结库存前再次校验幂等键，确保冻结、订单和明细在同一个事务中提交。 */
    @Transactional
    public CreateOrderResponse createOrder(CreateOrderRequest request) {
        Optional<CreateOrderResponse> existingOrder = findReplayableOrder(request);
        if (existingOrder.isPresent()) {
            return existingOrder.get();
        }

        // 条件更新将可用库存原子转为冻结库存，待支付订单不应提前计入实际消耗。
        int updatedRows = skuMapper.freezeAvailableQuantity(request.sku(), request.quantity());
        if (updatedRows != 1) {
            throw new InsufficientStockException(request.sku());
        }

        // 上面的库存更新会持有目标 SKU 行锁直到事务结束；训练延迟用于观察锁的持有时间。
        inventoryLockFaultInjector.pauseAfterInventoryLocked();

        SkuEntity sku = skuMapper.selectOne(new LambdaQueryWrapper<SkuEntity>()
                .eq(SkuEntity::getSku, request.sku())
                .eq(SkuEntity::getDeleteFlag, NOT_DELETED));
        if (sku == null) {
            throw new IllegalStateException("扣减库存后未查询到 SKU：" + request.sku());
        }

        String orderCode = "ORD-" + UUID.randomUUID().toString().replace("-", "").toUpperCase();
        OrderEntity order = createPendingOrder(orderCode, request.idempotencyKey());
        OrderItemEntity orderItem = createOrderItem(orderCode, sku.getSku(), sku.getSkuName(), request.quantity());

        // 库存扣减、订单头和订单明细必须在同一事务中提交；任一写入失败会回滚全部修改。
        requireSingleRow(orderMapper.insert(order), "创建订单失败");
        requireSingleRow(orderItemMapper.insert(orderItem), "创建订单明细失败");
        events.publishEvent(new AvailableStockChanged(sku.getSku()));
        return new CreateOrderResponse(orderCode, PENDING_PAYMENT_STATUS);
    }

    private static OrderEntity createPendingOrder(String orderCode, String idempotencyKey) {
        OrderEntity order = new OrderEntity();
        order.setOrderCode(orderCode);
        order.setIdempotencyKey(idempotencyKey);
        order.setOrderStatus(PENDING_PAYMENT);
        // 当前请求未包含定价信息；使用零金额满足既有非空字段，价格计算留待后续独立流程实现。
        order.setOriginalPrice(BigDecimal.ZERO);
        order.setDiscountPrice(BigDecimal.ZERO);
        order.setPayPrice(BigDecimal.ZERO);
        order.setDeleteFlag(NOT_DELETED);
        return order;
    }

    private static OrderItemEntity createOrderItem(String orderCode, String sku, String skuName, int quantity) {
        OrderItemEntity orderItem = new OrderItemEntity();
        orderItem.setOrderCode(orderCode);
        orderItem.setSku(sku);
        orderItem.setSkuName(skuName);
        orderItem.setOriginalUnitPrice(BigDecimal.ZERO);
        orderItem.setActualUnitPrice(BigDecimal.ZERO);
        orderItem.setQuantity(quantity);
        return orderItem;
    }

    private static void requireSingleRow(int affectedRows, String message) {
        if (affectedRows != 1) {
            throw new IllegalStateException(message);
        }
    }

    private static String toOrderStatus(Integer status) {
        return switch (status) {
            case PENDING_PAYMENT -> PENDING_PAYMENT_STATUS;
            case 1 -> "PAID";
            case 2 -> "CANCELLED";
            default -> "UNKNOWN";
        };
    }
}
