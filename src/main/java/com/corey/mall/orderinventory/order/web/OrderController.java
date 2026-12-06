package com.corey.mall.orderinventory.order.web;

import com.corey.mall.orderinventory.order.api.CreateOrderRequest;
import com.corey.mall.orderinventory.order.api.CreateOrderResponse;
import com.corey.mall.orderinventory.order.api.CancelOrderResponse;
import com.corey.mall.orderinventory.order.service.OrderCancellationService;
import com.corey.mall.orderinventory.order.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;
    private final OrderCancellationService orderCancellationService;

    public OrderController(OrderService orderService, OrderCancellationService orderCancellationService) {
        this.orderService = orderService;
        this.orderCancellationService = orderCancellationService;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CreateOrderResponse> createOrder(@Valid @RequestBody CreateOrderRequest request) {
        CreateOrderResponse response = orderService.createOrder(request);
        return ResponseEntity.ok(response);
    }

    /** 取消待支付订单，并释放该订单占用的冻结库存。 */
    @PostMapping(value = "/{orderCode}/cancel", produces = MediaType.APPLICATION_JSON_VALUE)
    public CancelOrderResponse cancelOrder(@PathVariable String orderCode) {
        return orderCancellationService.cancel(orderCode);
    }
}
