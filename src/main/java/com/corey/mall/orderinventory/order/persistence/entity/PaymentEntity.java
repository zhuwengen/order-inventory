package com.corey.mall.orderinventory.order.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@TableName("t_payment")
public class PaymentEntity {

    /** 支付记录主键。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 本系统的订单号。 */
    @TableField("order_code")
    private String orderCode;

    /** 支付平台标识，用于区分平台交易号的命名空间。 */
    @TableField("payment_platform")
    private String paymentPlatform;

    /** 支付平台返回的交易号。 */
    @TableField("platform_transaction_no")
    private String platformTransactionNo;

    /** 支付平台确认的支付金额，单位为元。 */
    @TableField("payment_amount")
    private BigDecimal paymentAmount;

    /** 支付金额使用的三位币种代码。 */
    private String currency;

    /** 支付平台确认成功的时间。 */
    @TableField("platform_paid_at")
    private LocalDateTime platformPaidAt;

    /** 本地处理状态：处理中、处理完成或需要人工处理。 */
    @TableField("process_status")
    private String processStatus;

    /** 本地订单和库存处理完成时间。 */
    @TableField("processed_at")
    private LocalDateTime processedAt;

    /** 转入人工处理的时间。 */
    @TableField("manual_required_at")
    private LocalDateTime manualRequiredAt;

    /** 本地处理尝试次数。 */
    @TableField("attempt_count")
    private Integer attemptCount;

    /** 最近一次本地处理失败的错误码。 */
    @TableField("last_error_code")
    private String lastErrorCode;

    /** 最近一次本地处理失败的中文摘要。 */
    @TableField("last_error_message")
    private String lastErrorMessage;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getOrderCode() { return orderCode; }
    public void setOrderCode(String orderCode) { this.orderCode = orderCode; }
    public String getPaymentPlatform() { return paymentPlatform; }
    public void setPaymentPlatform(String paymentPlatform) { this.paymentPlatform = paymentPlatform; }
    public String getPlatformTransactionNo() { return platformTransactionNo; }
    public void setPlatformTransactionNo(String platformTransactionNo) { this.platformTransactionNo = platformTransactionNo; }
    public BigDecimal getPaymentAmount() { return paymentAmount; }
    public void setPaymentAmount(BigDecimal paymentAmount) { this.paymentAmount = paymentAmount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public LocalDateTime getPlatformPaidAt() { return platformPaidAt; }
    public void setPlatformPaidAt(LocalDateTime platformPaidAt) { this.platformPaidAt = platformPaidAt; }
    public String getProcessStatus() { return processStatus; }
    public void setProcessStatus(String processStatus) { this.processStatus = processStatus; }
    public LocalDateTime getProcessedAt() { return processedAt; }
    public void setProcessedAt(LocalDateTime processedAt) { this.processedAt = processedAt; }
    public LocalDateTime getManualRequiredAt() { return manualRequiredAt; }
    public void setManualRequiredAt(LocalDateTime manualRequiredAt) { this.manualRequiredAt = manualRequiredAt; }
    public Integer getAttemptCount() { return attemptCount; }
    public void setAttemptCount(Integer attemptCount) { this.attemptCount = attemptCount; }
    public String getLastErrorCode() { return lastErrorCode; }
    public void setLastErrorCode(String lastErrorCode) { this.lastErrorCode = lastErrorCode; }
    public String getLastErrorMessage() { return lastErrorMessage; }
    public void setLastErrorMessage(String lastErrorMessage) { this.lastErrorMessage = lastErrorMessage; }
}
