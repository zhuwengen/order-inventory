package com.corey.mall.orderinventory.order.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Training-only fault injection placed immediately after the inventory row is updated.
 * The default delay is zero, so normal application behavior is unchanged unless the
 * training property is explicitly enabled.
 */
@Component
class InventoryLockFaultInjector {

    private final Duration delay;

    InventoryLockFaultInjector(
            @Value("${training.fault.inventory-lock-delay:0ms}") Duration delay) {
        this.delay = delay;
    }

    void pauseAfterInventoryLocked() {
        if (delay.isZero() || delay.isNegative()) {
            return;
        }

        try {
            Thread.sleep(delay.toMillis());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Inventory lock fault injection was interrupted", exception);
        }
    }
}
