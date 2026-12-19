package com.corey.mall.orderinventory.order.support;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** 仅供训练使用，在库存行更新后暂停以便观察行锁；默认延迟为零，不影响正常运行。 */
@Component
public class InventoryLockFaultInjector {

    private final Duration delay;

    InventoryLockFaultInjector(
            @Value("${training.fault.inventory-lock-delay:0ms}") Duration delay) {
        this.delay = delay;
    }

    public void pauseAfterInventoryLocked() {
        if (delay.isZero() || delay.isNegative()) {
            return;
        }

        try {
            Thread.sleep(delay.toMillis());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("库存锁训练暂停被中断", exception);
        }
    }
}
