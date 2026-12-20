package com.corey.mall.orderinventory.training;

import com.corey.mall.orderinventory.common.logging.LogPrintUtil;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.ScriptOutputType;
import io.lettuce.core.SetArgs;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** 由 scripts/lesson09.ps1 显式运行。使用临时 MySQL 和 Redis，不启动 Spring Boot。 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class StockCacheLabIT {

    private static final Logger LOG = LoggerFactory.getLogger(StockCacheLabIT.class);
    private JdbcTemplate db;
    private TransactionTemplate transaction;
    private RedisClient client;
    private StatefulRedisConnection<String, String> connection;
    private RedisCommands<String, String> redis;

    /** 只使用脚本新建的实验账号和随机端口，不提供默认地址或密码。 */
    @BeforeAll
    void prepare() {
        String password = System.getenv("L09_PASSWORD");
        int mysqlPort = Integer.parseInt(System.getenv("L09_MYSQL_PORT"));
        int redisPort = Integer.parseInt(System.getenv("L09_REDIS_PORT"));
        var source = new DriverManagerDataSource(
                "jdbc:mysql://127.0.0.1:" + mysqlPort + "/lesson09?allowPublicKeyRetrieval=true&sslMode=DISABLED",
                "lesson09", password);
        db = new JdbcTemplate(source);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(source));
        db.execute("""
                create table t_sku (
                    sku varchar(32) primary key,
                    total_qty bigint not null,
                    available_qty bigint not null
                ) engine=InnoDB
                """);
        db.execute("""
                create table cache_eviction (
                    id bigint auto_increment primary key,
                    sku varchar(32) not null,
                    attempts int not null default 0,
                    next_attempt datetime(3) not null default current_timestamp(3)
                ) engine=InnoDB
                """);
        client = RedisClient.create(RedisURI.Builder.redis("127.0.0.1", redisPort)
                .withPassword(password.toCharArray()).withTimeout(Duration.ofSeconds(3)).build());
        connection = client.connect();
        redis = connection.sync();
    }

    /** 释放连接和客户端线程，容器由启动脚本统一回收。 */
    @AfterAll
    void close() {
        if (connection != null) {
            connection.close();
        }
        if (client != null) {
            client.shutdown();
        }
    }

    /** 让所有线程先读到空缓存再竞争同一把锁，排除请求恰好串行的假阳性。 */
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void compareTwentyMisses(boolean doubleCheck) throws Exception {
        String sku = doubleCheck ? "HOT" : "CONTROL";
        db.update("insert into t_sku values (?, 7, 7)", sku);
        var stock = new StockCacheLab(sku, db, transaction, redis);
        int readers = 20;
        var missed = new CyclicBarrier(readers);
        var pool = Executors.newFixedThreadPool(readers);
        try {
            var results = new ArrayList<Future<Long>>();
            for (int i = 0; i < readers; i++) {
                results.add(pool.submit(() -> stock.available(doubleCheck, () -> awaitReaders(missed))));
            }
            for (Future<Long> result : results) {
                assertThat(result.get(15, TimeUnit.SECONDS)).isEqualTo(7L);
            }
            LogPrintUtil.info(LOG, "热点重建-结果", "锁内复查={}，首次未命中={}，回源={}，全部返回 7",
                    doubleCheck ? "开启" : "关闭", readers, stock.rebuilds());
            assertThat(stock.rebuilds()).isEqualTo(doubleCheck ? 1 : readers);
            assertThat(redis.ttl("lesson09:available:" + sku)).isBetween(1L, 120L);
        } finally {
            pool.shutdownNow();
        }
    }

    /** 20 个读者都已命中零值。对比直接回源和锁内再查正库存，两者都不实际扣减。 */
    @ParameterizedTest
    @CsvSource({"STALE,5,false,20", "REFILLED,5,true,1", "SOLD_OUT,0,true,20"})
    void compareCachedZero(String sku, int quantity, boolean recheck, int expectedReads) throws Exception {
        String key = "lesson09:available:" + sku;
        db.update("insert into t_sku values (?, ?, ?)", sku, quantity, quantity);
        redis.setex(key, StockCacheLab.SOLD_OUT_SECONDS, "0");
        int readers = 20;
        var barrier = new CyclicBarrier(readers);
        var reads = new AtomicInteger();
        var pool = Executors.newFixedThreadPool(readers);
        try {
            var results = new ArrayList<Future<String>>();
            for (int i = 0; i < readers; i++) {
                results.add(pool.submit(() -> {
                    assertThat(redis.get(key)).isEqualTo("0");
                    awaitReaders(barrier);
                    return refreshZero(sku, key, recheck, reads);
                }));
            }
            for (var result : results) {
                assertThat(result.get(15, TimeUnit.SECONDS)).isEqualTo(String.valueOf(quantity));
            }
            LogPrintUtil.info(LOG, "零值回查-结果", "首次读到零={}，MySQL={}，锁内复查={}，查库次数={}",
                    readers, quantity, recheck ? "开启" : "关闭", reads.get());
            assertThat(reads.get()).isEqualTo(expectedReads);
        } finally {
            pool.shutdownNow();
        }
    }

    /** 仅用于短时、无并发写入的实验。固定租期不续期，超时直接让实验失败。 */
    private String refreshZero(String sku, String key, boolean recheck, AtomicInteger reads)
            throws InterruptedException {
        String lock = key + ":lock";
        String owner = UUID.randomUUID().toString();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (redis.set(lock, owner, SetArgs.Builder.nx().ex(15)) == null) {
            if (System.nanoTime() >= deadline) {
                throw new AssertionError("等待库存回查锁超时");
            }
            TimeUnit.MILLISECONDS.sleep(10);
        }
        try {
            if (recheck) {
                String cached = redis.get(key);
                if (cached != null && Long.parseLong(cached) > 0) {
                    return cached;
                }
            }
            reads.incrementAndGet();
            long value = db.queryForObject("select available_qty from t_sku where sku = ?", Long.class, sku);
            int ttl = value == 0 ? StockCacheLab.SOLD_OUT_SECONDS : StockCacheLab.AVAILABLE_SECONDS;
            redis.setex(key, ttl, Long.toString(value));
            return redis.get(key);
        } finally {
            // 只释放自己的锁，校验与删除在 Redis 内原子执行。
            Long released = redis.eval("""
                    if redis.call('get', KEYS[1]) == ARGV[1] then
                        return redis.call('del', KEYS[1])
                    end
                    return 0
                    """, ScriptOutputType.INTEGER, new String[]{lock}, owner);
            assertThat(released).isOne();
        }
    }

    /** 限时等待所有读线程，避免错误的命中逻辑让实验一直挂起。 */
    private static void awaitReaders(CyclicBarrier barrier) {
        try {
            barrier.await(10, TimeUnit.SECONDS);
        } catch (Exception failure) {
            throw new AssertionError("并发请求未能全部到达首次未命中位置", failure);
        }
    }

    /** 验证正常提交直接删缓存，下一次读取才回填新库存。 */
    @Test
    void evictImmediatelyAfterCommit() {
        db.update("insert into t_sku values ('NORMAL', 2, 2)");
        var stock = new StockCacheLab("NORMAL", db, transaction, redis);
        assertThat(stock.available()).isEqualTo(2);
        stock.restock(3);
        assertThat(redis.get("lesson09:available:NORMAL")).isNull();
        assertThat(db.queryForObject("select count(*) from cache_eviction where sku='NORMAL'", Long.class)).isZero();
        assertThat(stock.available()).isEqualTo(5);
    }

    /** 首次删缓存用已断开的连接。重新创建处理实例，在售罄缓存自然过期之前完成恢复。 */
    @Test
    void recoverBeforeSoldOutTtl() throws Exception {
        db.update("insert into t_sku values ('ZERO', 0, 0)");
        String key = "lesson09:available:ZERO";
        var writer = client.connect();
        var stock = new StockCacheLab("ZERO", db, transaction, writer.sync());
        try {
            assertThat(stock.available()).isZero();
            assertThat(redis.ttl(key)).isBetween(1L, 30L);
        } finally {
            writer.close();
        }
        stock.restock(5);
        assertThat(db.queryForObject("select available_qty from t_sku where sku='ZERO'", Long.class)).isEqualTo(5);
        assertThat(redis.get(key)).isEqualTo("0");
        var task = db.queryForMap("select id, attempts, next_attempt from cache_eviction where sku='ZERO'");
        assertThat(task.get("attempts")).isEqualTo(1);
        LogPrintUtil.info(LOG, "补货后-失效失败", "MySQL=5，Redis=0，任务={}，下次重试（数据库时间）={}",
                task.get("id"), task.get("next_attempt"));

        var recovery = new StockCacheLab("ZERO", db, transaction, redis);
        TimeUnit.MILLISECONDS.sleep(1100);
        assertThat(redis.ttl(key)).isPositive();
        recovery.retryDue();
        assertThat(redis.get(key)).isNull();
        assertThat(db.queryForObject("select count(*) from cache_eviction where sku='ZERO'", Long.class)).isZero();
        assertThat(recovery.available()).isEqualTo(5);
        assertThat(redis.get(key)).isEqualTo("5");
        LogPrintUtil.info(LOG, "补货后-恢复完成", "MySQL=5，Redis=5，待重试=0");
    }
}
