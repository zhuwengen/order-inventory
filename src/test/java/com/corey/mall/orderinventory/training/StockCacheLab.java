package com.corey.mall.orderinventory.training;

import com.corey.mall.orderinventory.common.logging.LogPrintUtil;
import io.lettuce.core.RedisException;
import io.lettuce.core.api.sync.RedisCommands;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.atomic.AtomicInteger;

/** 第 09 课单 SKU 实验。一个实例只负责一个 SKU，同一 JVM 内共享重建锁。 */
final class StockCacheLab {

    private static final Logger LOG = LoggerFactory.getLogger(StockCacheLab.class);
    static final int SOLD_OUT_SECONDS = 30;
    static final int AVAILABLE_SECONDS = 120;

    private final String sku;
    private final String key;
    private final JdbcTemplate db;
    private final TransactionTemplate transaction;
    private final RedisCommands<String, String> redis;
    private final Object rebuildLock = new Object();
    private final AtomicInteger loads = new AtomicInteger();

    /** 只连接实验提供的资源，不读取项目的本地数据源配置。 */
    StockCacheLab(String sku, JdbcTemplate db, TransactionTemplate transaction,
                  RedisCommands<String, String> redis) {
        this.sku = sku;
        this.key = "lesson09:available:" + sku;
        this.db = db;
        this.transaction = transaction;
        this.redis = redis;
    }

    /** 正常查询路径始终在锁内复查。 */
    long available() {
        return available(true, () -> {});
    }

    /** 仅对照组关闭锁内复查。首次未命中后让所有读线程在抢锁前集合。 */
    long available(boolean doubleCheck, Runnable afterMiss) {
        String cached = redis.get(key);
        if (cached != null) {
            return Long.parseLong(cached);
        }
        afterMiss.run();
        synchronized (rebuildLock) {
            // 排队期间前一个线程可能已经重建，拿到锁只代表轮到自己执行。
            if (doubleCheck) {
                cached = redis.get(key);
                if (cached != null) {
                    return Long.parseLong(cached);
                }
            }
            int load = loads.incrementAndGet();
            long quantity = db.queryForObject(
                    "select available_qty from t_sku where sku = ?", Long.class, sku);
            int ttl = quantity == 0 ? SOLD_OUT_SECONDS : AVAILABLE_SECONDS;
            redis.setex(key, ttl, Long.toString(quantity));
            LogPrintUtil.info(LOG, "库存缓存-重建", "商品={}，回源次数={}，可用={}，有效期={} 秒",
                    sku, load, quantity, ttl);
            return quantity;
        }
    }

    /** 统计本实例查询 MySQL 可用库存的次数，命中缓存不计数。 */
    int rebuilds() {
        return loads.get();
    }

    /** 补货和失效任务一同提交，提交后才能删除缓存。调用时不得有外层事务。 */
    void restock(int amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("补货数量必须为正数");
        }
        Long id = transaction.execute(status -> {
            int rows = db.update("""
                    update t_sku set total_qty = total_qty + ?, available_qty = available_qty + ?
                    where sku = ?
                    """, amount, amount, sku);
            if (rows != 1) {
                throw new IllegalStateException("补货商品不存在");
            }
            db.update("insert into cache_eviction(sku) values (?)", sku);
            return db.queryForObject("select last_insert_id()", Long.class);
        });
        evict(id);
    }

    /** 由实验显式触发一轮到期扫描，重新创建处理实例后仍能从 MySQL 恢复。 */
    void retryDue() {
        db.queryForList("""
                select id from cache_eviction
                where sku = ? and next_attempt <= current_timestamp(3) order by id limit 20
                """, Long.class, sku).forEach(this::evict);
    }

    /** 删除与重建共用锁，避免慢查询在删除后回填旧值。重复删除已不存在的键也算成功。 */
    private void evict(long id) {
        synchronized (rebuildLock) {
            try {
                redis.del(key);
            } catch (RedisException failure) {
                db.update("""
                        update cache_eviction set attempts = attempts + 1,
                        next_attempt = current_timestamp(3) + interval 1 second where id = ?
                        """, id);
                LogPrintUtil.error(LOG, "库存缓存-失效待重试", failure, "商品={}，任务={}", sku, id);
                return;
            }
            db.update("delete from cache_eviction where id = ?", id);
            LogPrintUtil.info(LOG, "库存缓存-失效完成", "商品={}，任务={}", sku, id);
        }
    }
}
