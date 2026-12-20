-- 每次变更各有一条任务。旧任务成功时只删除自己的记录，不能误删同一商品的新任务。
CREATE TABLE t_stock_cache_eviction
(
    task_id       CHAR(36) CHARACTER SET ascii NOT NULL COMMENT '本次库存变更的失效任务号',
    sku           VARCHAR(32) NOT NULL COMMENT '数据库中的原始商品编码',
    retry_count   INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '已领取的后台重试次数，不含提交后首次尝试',
    next_retry_at DATETIME(3) NOT NULL COMMENT '允许下一次领取的数据库时间',
    created_at    DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '入队时间',
    PRIMARY KEY (task_id),
    INDEX idx_due (next_retry_at, task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='待删除的库存展示缓存，确认成功即移除';
