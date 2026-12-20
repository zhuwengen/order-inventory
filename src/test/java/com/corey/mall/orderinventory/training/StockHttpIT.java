package com.corey.mall.orderinventory.training;

import com.corey.mall.orderinventory.common.logging.LogPrintUtil;
import com.corey.mall.orderinventory.order.service.StockRestockService;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.codec.StringCodec;
import io.lettuce.core.output.StatusOutput;
import io.lettuce.core.protocol.CommandArgs;
import io.lettuce.core.protocol.CommandType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** 通过真实 HTTP 访问业务应用，只使用第 09 课临时容器。 */
@Execution(ExecutionMode.SAME_THREAD)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "training.stock-cache.enabled=true", "spring.flyway.enabled=false",
        "order.payment-timeout.enabled=false", "training.fault.inventory-lock-delay=0ms",
        "logging.level.com.corey.mall.orderinventory.order.persistence.mapper.SkuMapper=DEBUG"
})
// 测试账号仅能访问临时库，通过项目原有建表脚本初始化，不授予额外的系统库权限。
@Sql(scripts = {"/db/migration/V1__create_training_table.sql", "/db/migration/V2__create_order_inventory_tables.sql",
        "/db/migration/V3__create_payment_callback.sql", "/db/migration/V4__create_stock_cache_eviction.sql"},
        executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
class StockHttpIT {

    private static final Logger LOG = LoggerFactory.getLogger(StockHttpIT.class);
    private static final String KEY = "training:09:available:DEMO";
    private final HttpClient client = HttpClient.newHttpClient();

    @Autowired
    private JdbcTemplate db;

    @Autowired
    private StringRedisTemplate redis;

    @Autowired
    private StockRestockService restock;

    @Autowired
    private PlatformTransactionManager transactions;

    @Value("${local.server.port}")
    private int port;

    /** 任何一个随机端口缺失都会在应用启动前失败，禁止回退到默认库。 */
    @DynamicPropertySource
    static void isolatedResources(DynamicPropertyRegistry registry) {
        int mysql = Integer.parseInt(System.getenv("L09_MYSQL_PORT"));
        int cache = Integer.parseInt(System.getenv("L09_REDIS_PORT"));
        registry.add("spring.datasource.url", () -> "jdbc:mysql://127.0.0.1:" + mysql
                + "/lesson09?allowPublicKeyRetrieval=true&sslMode=DISABLED");
        registry.add("spring.datasource.username", () -> "lesson09");
        registry.add("spring.datasource.password", () -> System.getenv("L09_PASSWORD"));
        registry.add("spring.data.redis.url", () -> "redis://:" + System.getenv("L09_PASSWORD")
                + "@127.0.0.1:" + cache + "/0");
    }

    /** 连查、下单、幂等重放、取消，核对库存、缓存键以及接口快照。 */
    @Test
    void displayFollowsCommittedChanges() throws Exception {
        db.update("insert into t_sku(sku,total_qty,available_qty) values ('DEMO',10,10)");
        String path = "/api/skus/DEMO/stock";
        assertThat(redis.hasKey(KEY)).isFalse();
        assertThat(request(path, null, 200)).contains("\"availableQty\":10");
        assertThat(redis.opsForValue().get(KEY)).isEqualTo("10");
        assertThat(redis.getExpire(KEY)).isBetween(1L, 120L);
        assertThat(request(path, null, 200)).contains("\"availableQty\":10");

        String body = """
                {"idempotencyKey":"L09-ORDER","sku":"DEMO","quantity":3}
                """;
        String order = request("/api/orders", body, 200);
        String code = db.queryForObject("select order_code from t_order where idempotency_key='L09-ORDER'", String.class);
        assertThat(order).contains(code);
        checkChange(7, 3);
        assertThat(request(path, null, 200)).contains("\"availableQty\":7");
        assertThat(request("/api/orders", body, 200)).contains(code);
        assertThat(redis.opsForValue().get(KEY)).isEqualTo("7");
        request("/api/orders/" + code + "/cancel", "", 200);
        checkChange(10, 0);
        assertThat(request(path, null, 200)).contains("\"availableQty\":10");
        assertThat(redis.opsForValue().get(KEY)).isEqualTo("10");
    }

    /** 空商品不伪装成售罄，真实零库存可命中，旧零值也不能阻止有库存的新订单。 */
    @Test
    void staleZeroDoesNotRejectOrder() throws Exception {
        String path = "/api/skus/ZERO/stock";
        String key = "training:09:available:ZERO";
        request(path, null, 404);
        db.update("insert into t_sku(sku,total_qty,available_qty) values ('ZERO',0,0)");
        assertThat(request(path, null, 200)).contains("\"availableQty\":0");
        assertThat(redis.getExpire(key)).isBetween(1L, 30L);
        // 直接改实验库模拟补货提交但旧缓存未删除。这里只构造故障窗口。
        db.update("update t_sku set total_qty=5,available_qty=5 where sku='ZERO'");
        assertThat(request(path, null, 200)).contains("\"availableQty\":0");
        assertThat(redis.opsForValue().get(key)).isEqualTo("0");
        LogPrintUtil.info(LOG, "第九课-补货未失效", "数据库可用=5，Redis=0，页面=0");
        request("/api/orders", """
                {"idempotencyKey":"L09-ZERO","sku":"ZERO","quantity":1}
                """, 200);
        assertThat(redis.hasKey(key)).isFalse();
        assertThat(request(path, null, 200)).contains("\"availableQty\":4");
        assertThat(redis.opsForValue().get(key)).isEqualTo("4");
    }

    /** 数据库提交后即使删缓存失败，订单也应返回成功，回放和后台清理都不能重复冻结。 */
    @Test
    void committedOrderSurvivesDeletionFailure() throws Exception {
        String key = "training:09:available:BUY";
        String path = "/api/skus/BUY/stock";
        String body = """
                {"idempotencyKey":"L09-BUY","sku":"BUY","quantity":3}
                """;
        String count = "select count(*) from t_stock_cache_eviction where sku='BUY'";
        db.update("insert into t_sku(sku,total_qty,available_qty) values ('BUY',10,10)");
        request(path, null, 200);
        try {
            setTemporaryDeletePermission(false);
            String first = request("/api/orders", body, 200);
            assertThat(request("/api/orders", body, 200)).isEqualTo(first);
            assertThat(db.queryForObject(count, Integer.class)).isOne();
            assertThat(redis.opsForValue().get(key)).isEqualTo("10");
            assertThat(db.queryForObject("select available_qty from t_sku where sku='BUY'", Long.class)).isEqualTo(7);
            LogPrintUtil.info(LOG, "第九课-下单删除失败", "原单及回放均为 200，MySQL=7，Redis=10，待办=1");
        } finally {
            setTemporaryDeletePermission(true);
        }
        await().atMost(Duration.ofSeconds(12)).until(() -> db.queryForObject(count, Integer.class) == 0);
        assertThat(redis.hasKey(key)).isFalse();
        assertThat(request(path, null, 200)).contains("\"availableQty\":7");
        assertThat(redis.opsForValue().get(key)).isEqualTo("7");
        assertThat(db.queryForObject("select count(*) from t_order where idempotency_key='L09-BUY'", Integer.class))
                .isOne();
        assertThat(db.queryForObject("select frozen_qty from t_sku where sku='BUY'", Long.class)).isEqualTo(3);
        LogPrintUtil.info(LOG, "第九课-下单自动恢复", "订单=1，可用=7，冻结=3，Redis=7，待办=0");
    }

    /** 只在临时 Redis 内暂停 DEL，真正让首次失效和后台第一次重试收到拒绝。 */
    @Test
    void retryAfterRedisRecoversWithoutAnotherOrder() throws Exception {
        String key = "training:09:available:RECOVERY";
        String path = "/api/skus/RECOVERY/stock";
        db.update("insert into t_sku(sku,total_qty,available_qty) values ('RECOVERY',0,0)");
        assertThat(request(path, null, 200)).contains("\"availableQty\":0");
        long started = System.nanoTime();
        try {
            setTemporaryDeletePermission(false);
            restock.restock("RECOVERY", 5);
            assertThat(db.queryForObject("select available_qty from t_sku where sku='RECOVERY'", Long.class))
                    .isEqualTo(5);
            assertThat(redis.opsForValue().get(key)).isEqualTo("0");
            assertThat(request(path, null, 200)).contains("\"availableQty\":0");
            LogPrintUtil.info(LOG, "第九课-删除被拒", "补货已提交，MySQL=5，Redis=0，任务={}", pendingTask());
            await().atMost(Duration.ofSeconds(9)).until(() -> retries() >= 1);
            // 等待第一轮真实的 Redis 拒绝，不在领取之后立即恢复权限。
            await().during(Duration.ofMillis(600)).atMost(Duration.ofSeconds(2))
                    .until(() -> retries() >= 1 && "0".equals(redis.opsForValue().get(key)));
            LogPrintUtil.info(LOG, "第九课-重试期间", "任务={}，旧键剩余秒数={}", pendingTask(), redis.getExpire(key));
        } finally {
            setTemporaryDeletePermission(true);
        }
        // 只观察任务，不调用恢复方法，不做第二次补货或下单。
        await().atMost(Duration.ofSeconds(12)).until(() -> retries() == -1);
        long elapsed = Duration.ofNanos(System.nanoTime() - started).toMillis();
        assertThat(elapsed).isLessThan(25000);
        assertThat(redis.hasKey(key)).isFalse();
        assertThat(request(path, null, 200)).contains("\"availableQty\":5");
        assertThat(redis.opsForValue().get(key)).isEqualTo("5");
        assertThat(db.queryForObject("select total_qty from t_sku where sku='RECOVERY'", Long.class)).isEqualTo(5);
        LogPrintUtil.info(LOG, "第九课-自动恢复", "耗时={} 毫秒，MySQL=5，Redis=5，待办=0，无新订单", elapsed);
    }

    /** 在外层事务中先核对暂存记录，再主动回滚，确认数据库和旧缓存都未被误改。 */
    @Test
    void rollbackRemovesTaskAndKeepsCache() throws Exception {
        db.update("insert into t_sku(sku,total_qty,available_qty) values ('ROLLBACK',2,2)");
        request("/api/skus/ROLLBACK/stock", null, 200);
        String count = "select count(*) from t_stock_cache_eviction where sku='ROLLBACK'";
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            restock.restock("ROLLBACK", 3);
            assertThat(db.queryForObject(count, Integer.class)).isOne();
            status.setRollbackOnly();
        });
        assertThat(db.queryForObject(count, Integer.class)).isZero();
        assertThat(db.queryForObject("select available_qty from t_sku where sku='ROLLBACK'", Long.class)).isEqualTo(2);
        assertThat(redis.opsForValue().get("training:09:available:ROLLBACK")).isEqualTo("2");
        LogPrintUtil.info(LOG, "第九课-回滚核对", "事务内待办=1，回滚后待办=0，MySQL=2，Redis=2");
    }

    /** 模拟进程提交后没有发出第一次删除，且目标键已不存在，调度器仍应收尾。 */
    @Test
    void recoverOrphanedTaskWhenKeyAlreadyGone() {
        db.update("insert into t_stock_cache_eviction(task_id,sku,next_retry_at) values (uuid(),'ORPHAN',now(3))");
        await().atMost(Duration.ofSeconds(8)).until(() -> db.queryForObject(
                "select count(*) from t_stock_cache_eviction where sku='ORPHAN'", Integer.class) == 0);
    }

    /** 读取同一失效任务的退避次数，任务被清理后返回 -1。 */
    private int retries() {
        return db.queryForObject("""
                select coalesce(max(retry_count), -1) from t_stock_cache_eviction where sku='RECOVERY'
                """, Integer.class);
    }

    /** 保留数据库时钟上的下一次重试时间，便于与首次失败对照。 */
    private Object pendingTask() {
        return db.queryForMap("""
                select task_id, retry_count, next_retry_at from t_stock_cache_eviction where sku='RECOVERY'
                """);
    }

    /** 仅连接脚本生成随机凭据的临时容器，不能从应用配置获取用户的本机地址。 */
    private void setTemporaryDeletePermission(boolean allow) {
        int port = Integer.parseInt(System.getenv("L09_REDIS_PORT"));
        RedisClient client = RedisClient.create(RedisURI.Builder.redis("127.0.0.1", port)
                .withPassword(System.getenv("L09_PASSWORD").toCharArray()).build());
        try (var connection = client.connect()) {
            var args = new CommandArgs<>(StringCodec.UTF8).add("SETUSER").add("default").add(allow ? "+del" : "-del");
            String result = connection.sync().dispatch(CommandType.ACL, new StatusOutput<>(StringCodec.UTF8), args);
            assertThat(result).isEqualTo("OK");
        } finally {
            client.shutdown();
        }
    }

    /** 无需再次调用查询接口，先核对数据库与 Redis 的提交后状态。 */
    private void checkChange(int available, int frozen) {
        assertThat(db.queryForObject("select available_qty from t_sku where sku='DEMO'", Integer.class))
                .isEqualTo(available);
        assertThat(db.queryForObject("select frozen_qty from t_sku where sku='DEMO'", Integer.class))
                .isEqualTo(frozen);
        assertThat(redis.hasKey(KEY)).isFalse();
        LogPrintUtil.info(LOG, "第九课-提交后核对", "可用={}，冻结={}，旧缓存已删除", available, frozen);
    }

    /** 使用随机端口发起请求，保留教学所需的响应，限制单次等待时间。 */
    private String request(String path, String body, int expectedStatus) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(12));
        if (body != null) {
            builder.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        }
        var response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        LogPrintUtil.info(LOG, "第九课-接口", "路径={}，状态={}，响应={}", path, response.statusCode(), response.body());
        assertThat(response.statusCode()).isEqualTo(expectedStatus);
        return response.body();
    }
}
