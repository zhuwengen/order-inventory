package com.corey.mall.orderinventory.order.service;

import com.corey.mall.orderinventory.order.persistence.mapper.SkuMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 训练用的单次补货操作，只供内部调用，不向外开放库存写接口。 */
@Service
public class StockRestockService {

    private final SkuMapper mapper;
    private final ApplicationEventPublisher events;

    /** 补货与下单、取消共用可用量变更事件。 */
    public StockRestockService(SkuMapper mapper, ApplicationEventPublisher events) {
        this.mapper = mapper;
        this.events = events;
    }

    /** 数量必须为正。每次调用都会补货，不能将它当作缓存失败的重试动作。 */
    @Transactional
    public void restock(String sku, int quantity) {
        if (quantity <= 0 || mapper.restock(sku, quantity) != 1) {
            throw new IllegalArgumentException("补货数量必须为正且商品必须有效");
        }
        events.publishEvent(new AvailableStockChanged(mapper.findAvailableStock(sku).getSku()));
    }
}
