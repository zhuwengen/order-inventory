package com.corey.mall.orderinventory.order.service;

import com.corey.mall.orderinventory.common.logging.LogPrintUtil;
import com.corey.mall.orderinventory.order.api.StockResponse;
import com.corey.mall.orderinventory.order.persistence.mapper.SkuMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.stream.Stream;

/** 只为展示提供缓存。创建订单仍通过 MySQL 条件更新冻结库存。 */
@Service
public class StockQueryService {

    private static final Logger LOG = LoggerFactory.getLogger(StockQueryService.class);
    private static final String PREFIX = "training:09:available:";
    private final SkuMapper mapper;
    private final StringRedisTemplate redis;
    private final boolean enabled;
    // 固定数量的锁，避免为每个新商品永久创建一个锁。仅协调当前应用实例。
    private final Object[] locks = Stream.generate(Object::new).limit(128).toArray();

    /** 未打开训练开关时，查询与变更均不访问 Redis。 */
    public StockQueryService(SkuMapper mapper, StringRedisTemplate redis,
                             @Value("${training.stock-cache.enabled:false}") boolean enabled) {
        this.mapper = mapper;
        this.redis = redis;
        this.enabled = enabled;
    }

    /** 缓存中的零是有效值，缺键才重建。读缓存失败时直接查库。 */
    public StockResponse find(String sku) {
        if (!enabled) {
            return queryDatabase(sku);
        }
        String key = PREFIX + sku;
        StockResponse cached;
        try {
            cached = readCache(sku, key);
        } catch (DataAccessException | NumberFormatException failure) {
            LogPrintUtil.warn(LOG, "库存展示-读缓存失败", "商品={}，改查数据库，原因={}", sku, failure.toString());
            return queryDatabase(sku);
        }
        if (cached != null) {
            return cached;
        }

        synchronized (lockFor(sku)) {
            try {
                cached = readCache(sku, key);
            } catch (DataAccessException | NumberFormatException failure) {
                LogPrintUtil.warn(LOG, "库存展示-复查失败", "商品={}，改查数据库，原因={}", sku, failure.toString());
                return queryDatabase(sku);
            }
            if (cached != null) {
                return cached;
            }
            StockResponse result = queryDatabase(sku);
            // MySQL 可能忽略大小写等差异，只为库中的原始编码建键，确保变更时能删除。
            if (result == null || !sku.equals(result.sku())) {
                return result;
            }
            int seconds = result.availableQty() == 0 ? 30 : 120;
            try {
                redis.opsForValue().set(key, Long.toString(result.availableQty()), Duration.ofSeconds(seconds));
                LogPrintUtil.info(LOG, "库存展示-回填", "商品={}，可用={}，有效期={} 秒", sku, result.availableQty(), seconds);
            } catch (DataAccessException failure) {
                LogPrintUtil.warn(LOG, "库存展示-回填失败", "商品={}，返回数据库结果，原因={}", sku, failure.toString());
            }
            return result;
        }
    }

    /** 与本实例的回填共用锁。键已不存在也算成功，连接异常由任务处理器负责重试。 */
    void evict(String sku) {
        synchronized (lockFor(sku)) {
            Boolean removed = redis.delete(PREFIX + sku);
            if (removed == null) {
                throw new IllegalStateException("未收到 Redis 删除结果");
            }
            LogPrintUtil.info(LOG, "库存展示-缓存失效", "商品={}，删除旧值={}", sku, removed);
        }
    }

    /** 快速读取展示快照，保留空值表示缓存未命中。 */
    private StockResponse readCache(String sku, String key) {
        String value = redis.opsForValue().get(key);
        if (value == null) {
            return null;
        }
        long quantity = Long.parseLong(value);
        LogPrintUtil.info(LOG, "库存展示-命中", "商品={}，可用={}", sku, quantity);
        return new StockResponse(sku, quantity);
    }

    /** 未查询到有效商品时，交给接口返回 404。 */
    private StockResponse queryDatabase(String sku) {
        var row = mapper.findAvailableStock(sku);
        LogPrintUtil.info(LOG, "库存展示-查库", "商品={}，可用={}", sku, row == null ? null : row.getAvailableQty());
        return row == null ? null : new StockResponse(row.getSku(), row.getAvailableQty());
    }

    /** 保证同一商品始终映射到相同的锁。 */
    private Object lockFor(String sku) {
        return locks[Math.floorMod(sku.hashCode(), locks.length)];
    }
}
