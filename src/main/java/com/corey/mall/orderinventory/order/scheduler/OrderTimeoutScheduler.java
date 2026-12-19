package com.corey.mall.orderinventory.order.scheduler;

import com.corey.mall.orderinventory.common.logging.LogPrintUtil;
import com.corey.mall.orderinventory.order.exception.OrderCancellationException;
import com.corey.mall.orderinventory.order.persistence.mapper.OrderMapper;
import com.corey.mall.orderinventory.order.service.OrderCancellationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/** 定期查找超时未支付的订单，并委托取消事务释放库存。 */
@Component
@ConditionalOnProperty(prefix = "order.payment-timeout", name = "enabled", havingValue = "true")
public class OrderTimeoutScheduler {

    private static final Logger log = LoggerFactory.getLogger(OrderTimeoutScheduler.class);

    private final OrderMapper orderMapper;
    private final OrderCancellationService orderCancellationService;
    private final Duration paymentTimeout;
    private final int batchSize;

    /** 注入订单查询、取消事务及超时扫描配置。 */
    public OrderTimeoutScheduler(
            OrderMapper orderMapper,
            OrderCancellationService orderCancellationService,
            @Value("${order.payment-timeout.timeout:PT30M}") Duration paymentTimeout,
            @Value("${order.payment-timeout.batch-size:100}") int batchSize) {
        this.orderMapper = orderMapper;
        this.orderCancellationService = orderCancellationService;
        this.paymentTimeout = paymentTimeout;
        this.batchSize = batchSize;
    }

    /** 扫描一批过期订单；每个订单的状态迁移与库存释放由取消事务原子完成。 */
    @Scheduled(fixedDelayString = "${order.payment-timeout.scan-interval:PT1M}")
    public void closeExpiredOrders() {
        LocalDateTime expiredBefore = LocalDateTime.now().minus(paymentTimeout);
        List<String> orderCodes = orderMapper.selectExpiredPendingOrderCodes(expiredBefore, batchSize);
        int closedCount = 0;

        for (String orderCode : orderCodes) {
            try {
                orderCancellationService.cancel(orderCode);
                closedCount++;
            } catch (OrderCancellationException exception) {
                LogPrintUtil.warn(log, "超时关单-状态已变化",
                        "订单 {} 未执行超时取消，原因：{}", orderCode, exception.getMessage());
            } catch (RuntimeException exception) {
                LogPrintUtil.error(log, "超时关单-处理失败", exception,
                        "订单 {} 超时取消失败", orderCode);
            }
        }

        LogPrintUtil.info(log, "超时关单-扫描完成",
                "本轮扫描 {} 条订单，成功关闭 {} 条", orderCodes.size(), closedCount);
    }
}
