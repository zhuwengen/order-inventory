# Order Inventory

## 1. 项目简介

Order Inventory 是一个基于 Spring Boot 的订单与库存服务项目，包含订单创建、库存冻结、幂等处理、MySQL/Flyway、Druid 连接池和 Actuator 指标。

## 2. 技术环境

- Java 17
- Spring Boot 4.1.1
- Maven Wrapper（推荐使用项目内的 `mvnw.cmd`，无需单独安装 Maven）
- Spring Web MVC
- Spring JDBC
- Druid 1.2.28
- MySQL Connector/J
- Flyway 与 `flyway-mysql`
- Spring Boot Actuator
- MySQL 8.x（建议）

## 3. 本地环境准备

1. 安装并启动 MySQL，确保本地 `3306` 端口可访问。
2. 安装 JDK 17，并确认命令行可执行：

   ```powershell
   java -version
   ```

3. 创建数据库。迁移脚本只负责创建表，不会创建数据库本身：

   ```sql
   CREATE DATABASE order_inventory
     DEFAULT CHARACTER SET utf8mb4
     COLLATE utf8mb4_unicode_ci;
   ```

4. 检查 `src/main/resources/application.yml` 或 `src/main/resources/application-local.yml` 中的数据源配置。当前本地默认连接为：

   ```yaml
   spring:
     datasource:
       url: "jdbc:mysql://localhost:3306/order_inventory?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai"
       username: root
       password: root
   ```

   请按本机 MySQL 账号修改用户名和密码。请勿提交包含真实密码的配置文件。

## 4. 数据库初始化与迁移

数据库迁移脚本位于 `src/main/resources/db/migration/`，文件名遵循 Flyway 的版本化迁移格式：`V<版本号>__<描述>.sql`。

当前已有迁移：

- `V1__create_training_table.sql`：创建 `t_training_record` 表，包含自增主键、描述和创建时间字段。

本地配置文件 `application-local.yml` 已启用 Flyway，并指定迁移目录为 `classpath:db/migration`。以 `local` Profile 启动应用时，Flyway 会在连接到 `order_inventory` 后执行尚未应用的迁移。

新增表结构时，请创建新的迁移文件，例如 `V2__create_order_table.sql`；不要修改已经在其他环境执行过的版本化迁移脚本。

## 5. 应用启动步骤

在项目根目录执行以下命令。

1. 先下载依赖、编译并运行测试：

   ```powershell
   .\mvnw.cmd test
   ```

2. 使用本地 Profile 启动应用，以启用 Flyway 迁移：

   ```powershell
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--spring.profiles.active=local"
   ```

3. 或先打包再运行：

   ```powershell
   .\mvnw.cmd clean package
   java -jar .\target\order-inventory-0.0.1-SNAPSHOT.jar --spring.profiles.active=local
   ```

首次构建会下载 Maven 和项目依赖，耗时通常比后续构建更长。

## 6. 启动成功的验证方法

应用默认使用 Spring Boot 的 `8080` 端口。启动成功后，在另一个 PowerShell 窗口执行：

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
```

预期响应中应包含：

```json
{
  "status": "UP"
}
```

项目暴露了 `health` 和 `metrics` Actuator 端点。Druid 训练指标包括：

- `druid.connections.active`：正在使用的连接数
- `druid.connections.idle`：空闲连接数
- `druid.connections.max`：最大连接数
- `druid.connections.waiting`：等待获取连接的线程数
- `druid.wait.count`：累计等待次数
- `druid.wait.millis`：累计等待时长

例如查看当前活跃连接数：

```powershell
Invoke-RestMethod http://localhost:8080/actuator/metrics/druid.connections.active
```

### 创建订单与幂等重试

`POST /api/orders` 每次创建单个 SKU 的订单。客户端为每笔新订单生成一个未使用过的 `idempotencyKey`，超时重试时保留原键、`sku` 和 `quantity`。

- 同键、同 SKU、同数量返回 HTTP 200、原订单号和当前状态，库存只冻结一次。
- 同键但更换 SKU 或购买数量时，接口返回 HTTP 409。客户端应核对原请求，停止自动重试。仅当用户确认要另下一单时才使用新键。

```json
{
  "code": "IDEMPOTENCY_KEY_CONFLICT",
  "message": "幂等键与原请求参数不一致"
}
```

库存不足同样返回 HTTP 409，业务码为 `INSUFFICIENT_STOCK`，调用方应根据 `code` 区分原因。

## 7. 库存行锁故障注入训练

故障注入点位于库存原子 `UPDATE` 成功之后、事务提交之前。此时目标 SKU 行锁已经确定被当前事务持有，延迟不会混入“请求还未拿到锁”的歧义。

默认延迟为 `0ms`，不会影响正常运行。按下面方式启动可注入 2 秒停顿：

```powershell
$env:SPRING_PROFILES_ACTIVE = 'local'
$env:TRAINING_INVENTORY_LOCK_DELAY = '2s'
.\mvnw.cmd spring-boot:run
```

向同一个 SKU 并发发起订单请求时，重点观察：

1. 第一条请求持有库存行锁并在事务内停顿。
2. 后续最多 9 条请求占用连接并等待同一行锁。
3. 再后续请求等待 Druid 连接，`druid.connections.waiting` 上升。
4. 将 `max-active` 从 10 增加到 20 只会把更多等待转移到 MySQL，不会消除热点行锁。

训练结束后停止应用，并清除本次终端中的变量：

```powershell
Remove-Item Env:TRAINING_INVENTORY_LOCK_DELAY -ErrorAction SilentlyContinue
Remove-Item Env:SPRING_PROFILES_ACTIVE -ErrorAction SilentlyContinue
```

## 8. 取消待支付订单

取消入口：`POST /api/orders/{orderCode}/cancel`。成功后返回订单号和 `CANCELLED` 状态；重复取消幂等返回同一结果。已支付订单返回 HTTP 409，找不到订单返回 HTTP 404。取消状态更新与冻结库存释放在同一本地事务中完成。

支付回调和取消操作都会先锁定同一订单行，再执行状态迁移。并发时只有一个操作能从待支付状态成功迁移：支付先成功则库存转为已消耗、取消返回冲突；取消先成功则冻结库存回到可用，之后到达的支付通知记录为需要人工处理，不会把订单改成已支付。

超时关单由定时扫描复用同一个取消事务。扫描默认关闭，避免启动应用时批量处理已有待支付订单。确认测试数据后，可通过启动参数启用并缩短阈值，例如 `--order.payment-timeout.enabled=true --order.payment-timeout.timeout=PT2M --order.payment-timeout.scan-interval=PT5S`。扫描按创建时间处理待支付订单，默认每批最多 100 条；支付成功的订单不会被关闭。

## 9. 模拟支付成功回调

支付回调入口：`POST /api/payments/callback`。该入口当前用于本地训练，不包含真实支付平台签名验签。

```json
{
  "paymentPlatform": "MOCK",
  "platformTransactionNo": "PAY-TEST-001",
  "orderCode": "替换为待支付订单号",
  "amount": 0,
  "currency": "CNY",
  "platformPaidAt": "2026-12-06T15:00:00"
}
```

`amount` 必须等于订单的 `pay_price`。当前创建订单接口尚未实现定价，训练订单金额为 `0`，因此本地模拟回调用 `0`。真实支付业务必须先完成订单定价并启用平台验签。

成功受理后返回 `{"code":"ACK","message":"回调已接收"}`。相同平台和平台交易号重复提交会幂等确认。支付事实先写入 `t_payment`，订单状态和冻结库存转已消耗在同一事务更新，最后将支付处理状态改为 `COMPLETED`。本地业务处理失败时支付记录转为 `MANUAL_REQUIRED`，订单库存事务回滚。

V3 迁移新增 `t_payment` 和订单 `payment_id`。启动前应确认本地 MySQL 连接正确，Flyway 会自动执行未应用迁移。

## 10. 常见问题与排查

### 日志格式

业务代码通过 SLF4J 记录日志，Logback 配置位于 `src/main/resources/logback-spring.xml`。本地控制台日志使用 UTF-8 编码，并按时间、级别、线程和类名输出；业务日志正文使用中文和参数化占位符。

### 无法连接 MySQL

确认 MySQL 服务正在运行、端口为 `3306`，并核对数据库名、用户名和密码。可以使用 MySQL 客户端验证连接：

```powershell
mysql -h localhost -P 3306 -u root -p order_inventory
```

如果 MySQL 使用了不同的主机、端口或账号，请同步更新对应 Profile 的 `spring.datasource` 配置。

### 提示数据库 `order_inventory` 不存在

先执行“本地环境准备”中的 `CREATE DATABASE` 语句。Flyway 迁移不会替你创建数据库。

### Flyway 没有执行迁移

请确认以 `local` Profile 启动，且使用的是 `src/main/resources/application-local.yml` 中的 `spring.flyway.enabled: true` 配置。也请检查迁移文件位于 `src/main/resources/db/migration/`，并符合 Flyway 命名规则。

### 构建时下载依赖很慢或失败

首次执行 `mvnw.cmd` 会从 Maven Central 下载 Maven 与依赖。请检查网络连接、代理或镜像仓库设置，然后重试：

```powershell
.\mvnw.cmd -U test
```

### 健康检查返回非 `UP`

先查看应用启动日志。若数据库组件状态异常，优先检查 MySQL 是否启动、数据源连接信息是否正确，以及当前账号是否有访问 `order_inventory` 的权限。

### 端口 8080 已被占用

停止占用该端口的进程，或在配置中设置其他端口，例如：

```yaml
server:
  port: 8081
```
