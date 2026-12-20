package com.corey.mall.orderinventory.order.scheduler;

import com.corey.mall.orderinventory.common.logging.LogPrintUtil;
import com.corey.mall.orderinventory.order.persistence.mapper.StockEvictionMapper;
import com.corey.mall.orderinventory.order.service.StockEvictionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 主动扫描已提交的缓存失效任务，无需用户再下单触发。 */
@Component
@ConditionalOnProperty(name = "training.stock-cache.enabled", havingValue = "true")
public class StockEvictionScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(StockEvictionScheduler.class);
    private final StockEvictionMapper tasks;
    private final StockEvictionService service;

    /** 注入待办查询和单条处理逻辑。 */
    public StockEvictionScheduler(StockEvictionMapper tasks, StockEvictionService service) {
        this.tasks = tasks;
        this.service = service;
    }

    /** 一条任务失败时保留原记录，后续任务继续处理。 */
    @Scheduled(initialDelayString = "PT2S", fixedDelayString = "${training.stock-cache.scan-interval:PT1S}")
    public void retryDue() {
        for (var task : tasks.findDue()) {
            try {
                service.retry(task);
            } catch (RuntimeException failure) {
                LogPrintUtil.error(LOG, "库存展示-重试失败", failure,
                        "任务={}，商品={}，到期后继续重试", task.taskId(), task.sku());
            }
        }
    }
}
