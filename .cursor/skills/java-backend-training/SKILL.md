---
name: java-backend-training
description: 在订单库存项目中新增 Java 类、调整包结构、实现业务或评审代码时，按模块和职责确定类的归属，落实异常处理、测试隔离、中文注释与日志、事务和库存约束及训练证据规范。
---

# Java 后端训练编码规范

本 skill 用于订单库存项目及其训练路线中的 Java 后端编码、重构和评审。

## 项目基线

- 保持 Java 17、Spring Boot、MyBatis-Plus、MySQL 和 Flyway 的现有项目结构。修改前先查看相邻实现与迁移脚本。
- 优先交付能观察业务结果的小型纵向切片。没有明确需求和收益时，不增加基础设施或极端异常分支。
- 明确业务状态迁移与库存不变量。按现有设计使用条件 SQL 和本地事务，并说明跨资源一致性的边界。
- 让改动易于评审。保留用户的无关修改与现有数据；除非用户要求启动应用或执行迁移，不操作其数据库。

## 包结构与类的归属

根包为 `com.corey.mall.orderinventory`。新增类先判断所属业务模块，再按职责选择子包。以下以 `order` 为例。仅在有实际类时创建包。已有类尚未迁移时，先查找并复用现有实现，避免在目标包另建同名类。仅在任务包含目录调整时移动已有文件。

### 业务模块

- `order.api` 放接口请求、响应和字段校验约束。使用 `CreateOrderRequest`、`CreateOrderResponse` 等表达接口契约，避免直接暴露持久化实体。
- `order.web` 放 Controller，负责 HTTP 参数绑定、触发校验、调用服务和返回响应。库存扣减、幂等判断和订单状态迁移交给服务层。
- `order.service` 放业务规则、流程编排和事务服务。保留 `OrderService` 与 `OrderTransactionService` 的事务边界，确保创建失败后的回读发生在事务回滚之后。仅在有实际抽象需求时引入接口与实现类。
- `order.exception` 放业务异常，如 `InsufficientStockException`、`IdempotencyKeyConflictException`、`OrderCancellationException`、`PaymentProcessingException`。业务层抛出或处理异常，对外响应由 Web 层统一转换。
- `order.scheduler` 放定时任务入口，如 `OrderTimeoutScheduler`。负责触发、分批查询和逐条调度。关单与库存释放复用取消服务的单笔事务，避免把整批扫描包进一个事务。
- `order.support` 放只服务于订单模块的辅助组件，如运行时库存持锁延迟注入器 `InventoryLockFaultInjector`。有独立业务规则或事务职责的类归入 `order.service`。
- `order.persistence.entity` 放数据库表映射实体，`order.persistence.mapper` 放 MyBatis Mapper、查询和条件更新 SQL。由服务层结合业务条件解释受影响行数。

### 公共能力与错误响应

- `common.config` 放跨模块的通用配置。按用途归类专用配置，例如 `DruidMetricsConfiguration` 归入 `common.metrics`，负责指标注册和采集。
- `common.logging` 放 `LogPrintUtil` 等日志工具。只有跨模块复用且不依赖具体业务规则的工具才放入 `common`，优先按用途命名子包。模块专用组件留在所属模块。
- `common.error` 放统一错误响应 `ApiErrorResponse` 和现有错误码定义 `BusinessErrorCode`。`common.web` 放 `GlobalExceptionHandler`，负责将对外异常映射为 HTTP 状态、稳定错误码和中文提示。
- 相同 HTTP 状态可对应不同业务原因。例如库存不足与幂等键参数冲突都返回 409，分别使用 `INSUFFICIENT_STOCK` 和 `IDEMPOTENCY_KEY_CONFLICT`。内部已处理的异常无需一律暴露为 HTTP 错误。

### 生产代码、测试与训练演示

- 应用运行所需代码放在 `src/main/java`。由下单服务注入的 `InventoryLockFaultInjector` 保留在主源码的 `order.support`，默认延迟为零，仅通过训练配置启用。
- 自动化测试放在 `src/test/java`，包路径与被测类对应。例如 `InventoryLockFaultInjectorTest` 放在测试源码的 `order.support`。
- 独立教学演示放在 `src/test/java/com/corey/mall/orderinventory/training`，例如 `InventoryRaceDemo`。保留可运行的演示入口，演示结果与自动化断言分别记录。

### 调整包结构时

- 同步检查 `package`、导入、测试包、Spring 组件扫描和 MyBatis 映射引用。关注包级可见性，特别是 `PaymentProcessingException` 的构造器与错误码访问方法、`InventoryLockFaultInjector` 的类和调用方法。只开放跨包调用所需的成员。
- 纯目录重构与业务行为修改分开交付。保持既有接口契约、事务边界和配置开关，避免因移动类而改变组件装配或异常处理。

## 中文注释与格式

- 新增或实质修改的方法使用中文 JavaDoc，说明用途、重要前置条件、副作用、事务边界或失败行为；不要只重复方法名。
- 实体中的每个字段都写中文 JavaDoc，说明业务含义、单位和必要的状态语义。
- 每个注解单独占一行，紧挨着它所修饰的声明；禁止把注解和字段、方法声明写在同一行。
- 实体字段按“中文字段注释、注解、字段声明”的顺序排列；无关字段组之间空一行。
- 变量命名清楚，使用构造器注入、职责单一的方法和项目现有分层。除非任务明确需要，不新增 Lombok 或其他依赖。

```java
/** 当前待支付订单占用的冻结库存数量。 */
@TableField("frozen_qty")
private Integer frozenQuantity;

/**
 * 原子地将指定数量从冻结库存转为已消耗库存。
 *
 * @param skuId 要更新的 SKU 行 ID
 * @param quantity 要转为已消耗的数量
 * @return 更新行数；为零表示库存约束未满足
 */
int consumeFrozenQuantity(Long skuId, int quantity);
```

## 日志与接口提示

- 日志正文、日志事件名、校验提示、业务错误提示和异常对外提示均使用中文。错误码、状态枚举、数据库值、API 字段名及代码标识符按项目契约保留英文。
- 使用 `LogPrintUtil` 与 SLF4J 参数化消息；SLF4J 作为日志门面，输出格式与级别由 `src/main/resources/logback-spring.xml` 中的 Logback 配置控制。禁止使用 `System.out`、拼接变量构造日志，或输出密钥、凭据、完整支付报文和不必要的个人信息。
- 日志带稳定、可检索的中文事件名（如“支付回调-转人工”），仅记录排障所需业务标识；异常日志保留异常对象和堆栈。
- 为请求参数校验和未预期异常提供统一的中文错误响应；客户端通过稳定错误码识别类型，不依赖提示文本做逻辑判断。

## 训练交付方式

- 同一时间保持一个明确的实现断点和验收证据。优先完成一组连贯改动，避免因常规字段选择反复确认。
- 每项训练记录任务、证据、验收结果和准确恢复点。严格区分已实现、已编译、已测试和本地运行验证。
- 优先 Java 后端深度；在既定路线中保留 Vue、AI、Docker、CI/CD、团队效率、长沙优先及跨城市就业验证。
- 适用时映射现有 37 道面试题与 GAP 台账。不要重复已完成诊断，也不要把口头解释记为工程证据。
- 每周试运行投入约 5 小时；只有在风险或面试价值明确时才扩展边界场景。

## 验收与交接

- 只执行用户要求或本次授权变更所需的验证，并准确报告执行内容和未验证部分。
- 交接时说明修改文件、行为变化、验证证据、限制和下一项单一可执行动作。
- 新增数据库迁移时，说明迁移内容以及是否实际应用。
