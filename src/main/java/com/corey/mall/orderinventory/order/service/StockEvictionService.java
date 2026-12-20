package com.corey.mall.orderinventory.order.service;

import com.corey.mall.orderinventory.common.logging.LogPrintUtil;
import com.corey.mall.orderinventory.order.persistence.mapper.StockEvictionMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** 将库存变更和失效任务一起提交。Redis 操作只在提交完成后或后台执行。 */
@Service
@ConditionalOnProperty(name = "training.stock-cache.enabled", havingValue = "true")
public class StockEvictionService {

    private static final Logger LOG = LoggerFactory.getLogger(StockEvictionService.class);
    private final StockEvictionMapper tasks;
    private final StockQueryService stock;
    private final TaskExecutor acknowledgements;

    /** 将首次删除的数据库确认交给独立线程，避免提交回调占着原连接再等待第二条连接。 */
    public StockEvictionService(StockEvictionMapper tasks, StockQueryService stock,
                                @Qualifier("applicationTaskExecutor") TaskExecutor acknowledgements) {
        this.tasks = tasks;
        this.stock = stock;
        this.acknowledgements = acknowledgements;
    }

    /** 同步写入待办。入队失败时业务事务一同回滚，不能留下没有恢复记录的变更。 */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AvailableStockChanged change) {
        if (tasks.enqueue(change.taskId(), change.sku()) != 1) {
            throw new IllegalStateException("库存缓存失效任务未写入");
        }
    }

    /** 提交后立刻失效。删除或确认失败均保留原任务，不影响已提交的订单结果。 */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void afterCommit(AvailableStockChanged change) {
        try {
            stock.evict(change.sku());
            acknowledgements.execute(() -> acknowledge(change.taskId(), change.sku()));
        } catch (RuntimeException failure) {
            LogPrintUtil.error(LOG, "库存展示-首次失效待重试", failure,
                    "任务={}，商品={}，库存已提交，后台将再次删除缓存", change.taskId(), change.sku());
        }
    }

    /** 后台领取使用单条自动提交 SQL，不在 Redis 调用期间持有数据库事务。 */
    public void retry(StockEvictionMapper.DueTask task) {
        if (tasks.claim(task.taskId()) == 0) {
            return;
        }
        stock.evict(task.sku());
        if (tasks.complete(task.taskId()) == 1) {
            LogPrintUtil.info(LOG, "库存展示-重试完成", "任务={}，商品={}", task.taskId(), task.sku());
        }
    }

    /** 若 Redis 已经删掉但确认失败，下轮重复删除不存在的键也可以完成任务。 */
    private void acknowledge(String id, String sku) {
        try {
            tasks.complete(id);
        } catch (RuntimeException failure) {
            LogPrintUtil.error(LOG, "库存展示-确认失败", failure, "任务={}，商品={}，保留待办", id, sku);
        }
    }
}
