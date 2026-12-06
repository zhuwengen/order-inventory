package com.corey.mall.orderinventory.order.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;

@TableName("t_order")
public class OrderEntity {

    /** 订单记录主键。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 面向业务使用的订单号。 */
    @TableField("order_code")
    private String orderCode;

    /** 客户端提供的幂等键。 */
    @TableField("idempotency_key")
    private String idempotencyKey;

    /** 订单状态的数据库编码。 */
    @TableField("order_status")
    private Integer orderStatus;

    /** 支付平台确认的支付时间。 */
    @TableField("pay_time")
    private java.time.LocalDateTime payTime;

    /** 完成该订单支付的本地支付记录主键。 */
    @TableField("payment_id")
    private Long paymentId;

    /** 订单商品原价总额，单位为元。 */
    @TableField("original_price")
    private BigDecimal originalPrice;

    /** 订单优惠金额，单位为元。 */
    @TableField("discount_price")
    private BigDecimal discountPrice;

    /** 订单实际应付金额，单位为元。 */
    @TableField("pay_price")
    private BigDecimal payPrice;

    /** 软删除标记，零表示有效。 */
    @TableField("delete_flag")
    private Integer deleteFlag;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getOrderCode() {
        return orderCode;
    }

    public void setOrderCode(String orderCode) {
        this.orderCode = orderCode;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public Integer getOrderStatus() {
        return orderStatus;
    }

    public java.time.LocalDateTime getPayTime() { return payTime; }

    public Long getPaymentId() { return paymentId; }

    public void setOrderStatus(Integer orderStatus) {
        this.orderStatus = orderStatus;
    }

    public BigDecimal getOriginalPrice() {
        return originalPrice;
    }

    public void setOriginalPrice(BigDecimal originalPrice) {
        this.originalPrice = originalPrice;
    }

    public BigDecimal getDiscountPrice() {
        return discountPrice;
    }

    public void setDiscountPrice(BigDecimal discountPrice) {
        this.discountPrice = discountPrice;
    }

    public BigDecimal getPayPrice() {
        return payPrice;
    }

    public void setPayPrice(BigDecimal payPrice) {
        this.payPrice = payPrice;
    }

    public Integer getDeleteFlag() {
        return deleteFlag;
    }

    public void setDeleteFlag(Integer deleteFlag) {
        this.deleteFlag = deleteFlag;
    }
}
