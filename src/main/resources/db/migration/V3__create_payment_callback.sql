CREATE TABLE t_payment
(
    id                       BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_code               VARCHAR(50)     NOT NULL COMMENT '本系统订单号',
    payment_platform         VARCHAR(32)     NOT NULL COMMENT '支付平台标识',
    platform_transaction_no  VARCHAR(128)    NOT NULL COMMENT '支付平台交易号',
    payment_amount           DECIMAL(10, 2)  NOT NULL COMMENT '平台确认的支付金额',
    currency                 CHAR(3)         NOT NULL DEFAULT 'CNY' COMMENT '币种',
    platform_paid_at         DATETIME(3)     NOT NULL COMMENT '平台支付成功时间',
    process_status           VARCHAR(24)     NOT NULL COMMENT 'PROCESSING、COMPLETED、MANUAL_REQUIRED',
    callback_received_at     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '首次收到回调时间',
    processed_at             DATETIME(3)     NULL COMMENT '本地处理完成时间',
    manual_required_at       DATETIME(3)     NULL COMMENT '转人工处理时间',
    attempt_count            INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT '本地处理次数',
    processing_token         VARCHAR(64)     NULL COMMENT '处理租约令牌',
    processing_lease_until  DATETIME(3)     NULL COMMENT '处理租约到期时间',
    last_error_code          VARCHAR(64)     NULL COMMENT '最近错误码',
    last_error_message       VARCHAR(500)    NULL COMMENT '最近错误摘要',
    create_time              DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time              DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_platform_transaction (payment_platform, platform_transaction_no),
    KEY idx_order_code (order_code),
    KEY idx_status_lease (process_status, processing_lease_until)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '支付事实及本地订单库存处理状态';

ALTER TABLE t_order
    ADD COLUMN payment_id BIGINT UNSIGNED NULL COMMENT '成功支付的 t_payment.id',
    ADD UNIQUE KEY uk_order_payment (payment_id);
