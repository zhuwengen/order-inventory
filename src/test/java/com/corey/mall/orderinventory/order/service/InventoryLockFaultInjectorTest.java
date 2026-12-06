package com.corey.mall.orderinventory.order.service;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertTimeout;

class InventoryLockFaultInjectorTest {

    @Test
    void disabledDelayReturnsImmediately() {
        InventoryLockFaultInjector injector = new InventoryLockFaultInjector(Duration.ZERO);

        assertTimeout(Duration.ofMillis(100), injector::pauseAfterInventoryLocked);
    }
}
