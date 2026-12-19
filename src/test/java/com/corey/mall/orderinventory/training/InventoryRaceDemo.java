package com.corey.mall.orderinventory.training;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class InventoryRaceDemo {

    /** 模拟两个线程争抢最后一件库存。 */
    static void runRound(ExecutorService pool, boolean safe) throws Exception {
        AtomicInteger available = new AtomicInteger(1);
        AtomicInteger frozen = new AtomicInteger(0);
        CyclicBarrier barrier = new CyclicBarrier(2);

        Callable<Boolean> reserve = () -> {
            if (safe) {
                // 两个线程同时进入原子扣减。
                barrier.await();
                if (!available.compareAndSet(1, 0)) {
                    return false;
                }
            } else {
                // 两个线程先读到相同库存，再分别扣减。
                int observed = available.get();
                barrier.await();
                if (observed < 1) {
                    return false;
                }
                available.decrementAndGet();
            }
            frozen.incrementAndGet();
            return true;
        };

        Future<Boolean> first = pool.submit(reserve);
        Future<Boolean> second = pool.submit(reserve);
        int success = (first.get() ? 1 : 0) + (second.get() ? 1 : 0);

        System.out.printf("模式=%s，可用=%d，冻结=%d，成功=%d%n",
                safe ? "原子更新" : "先读后写",
                available.get(), frozen.get(), success);
    }

    /** 两种方案分别运行 20 轮。 */
    public static void main(String[] args) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < 20; i++) {
                runRound(pool, false);
                runRound(pool, true);
            }
        } finally {
            pool.shutdown();
        }
    }
}