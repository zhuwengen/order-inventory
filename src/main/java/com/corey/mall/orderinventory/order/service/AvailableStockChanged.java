package com.corey.mall.orderinventory.order.service;

import java.util.UUID;

/** 一次变更对应一个任务号。事件不携带库存数量，避免旧任务覆盖最新库存。 */
record AvailableStockChanged(String taskId, String sku) {

    /** 在同一业务事务内生成编号，供入队和提交后确认共用。 */
    AvailableStockChanged(String sku) {
        this(UUID.randomUUID().toString(), sku);
    }
}
