package com.corey.mall.orderinventory.order.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;

@TableName("t_order_item")
public class OrderItemEntity {

    /** 订单明细记录主键。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属订单号。 */
    @TableField("order_code")
    private String orderCode;

    /** 商品 SKU 编码。 */
    private String sku;

    /** 创建订单时记录的商品名称快照。 */
    @TableField("sku_name")
    private String skuName;

    /** 商品原始单价，单位为元。 */
    @TableField("original_unit_price")
    private BigDecimal originalUnitPrice;

    /** 商品优惠后的实际单价，单位为元。 */
    @TableField("actual_unit_price")
    private BigDecimal actualUnitPrice;

    /** 本订单购买的商品数量。 */
    private Integer quantity;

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

    public String getSku() {
        return sku;
    }

    public void setSku(String sku) {
        this.sku = sku;
    }

    public String getSkuName() {
        return skuName;
    }

    public void setSkuName(String skuName) {
        this.skuName = skuName;
    }

    public BigDecimal getOriginalUnitPrice() {
        return originalUnitPrice;
    }

    public void setOriginalUnitPrice(BigDecimal originalUnitPrice) {
        this.originalUnitPrice = originalUnitPrice;
    }

    public BigDecimal getActualUnitPrice() {
        return actualUnitPrice;
    }

    public void setActualUnitPrice(BigDecimal actualUnitPrice) {
        this.actualUnitPrice = actualUnitPrice;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public Integer getDeleteFlag() {
        return deleteFlag;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }
}
