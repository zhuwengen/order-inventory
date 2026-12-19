package com.corey.mall.orderinventory.order.exception;

import com.corey.mall.orderinventory.common.error.BusinessErrorCode;

/** 同一幂等键被用于不同的下单参数，拒绝回放原订单。 */
public class IdempotencyKeyConflictException extends RuntimeException {

    /** 使用统一的业务提示，避免向调用方泄露原订单信息。 */
    public IdempotencyKeyConflictException() {
        super(BusinessErrorCode.IDEMPOTENCY_KEY_CONFLICT.getDefaultMessage());
    }
}
