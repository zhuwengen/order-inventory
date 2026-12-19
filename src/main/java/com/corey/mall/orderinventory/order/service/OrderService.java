package com.corey.mall.orderinventory.order.service;

import com.corey.mall.orderinventory.order.api.CreateOrderRequest;
import com.corey.mall.orderinventory.order.api.CreateOrderResponse;
import com.corey.mall.orderinventory.order.exception.InsufficientStockException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
public class OrderService {

    private final OrderTransactionService orderTransactionService;

    public OrderService(OrderTransactionService orderTransactionService) {
        this.orderTransactionService = orderTransactionService;
    }

    /** 仅重放与原订单商品和数量一致的请求，首次下单才进入创建事务。 */
    public CreateOrderResponse createOrder(CreateOrderRequest request) {
        return orderTransactionService.findReplayableOrder(request)
                .orElseGet(() -> createNewOrder(request));
    }

    /** 并发创建失败后，在原事务回滚完成后回读胜出的订单，并校验原请求参数。 */
    private CreateOrderResponse createNewOrder(CreateOrderRequest request) {
        try {
            return orderTransactionService.createOrder(request);
        } catch (DuplicateKeyException | InsufficientStockException exception) {
            return orderTransactionService.findReplayableOrder(request)
                    .orElseThrow(() -> exception);
        }
    }
}
