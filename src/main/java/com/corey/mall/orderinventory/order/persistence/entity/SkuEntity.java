package com.corey.mall.orderinventory.order.persistence.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("t_sku")
public class SkuEntity {

    /** SKU 记录主键。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 商品 SKU 编码。 */
    private String sku;

    /** 商品名称。 */
    @TableField("sku_name")
    private String skuName;

    /** 商品库存总量。 */
    @TableField("total_qty")
    private Long totalQty;

    /** 可供新订单占用的库存数量。 */
    @TableField("available_qty")
    private Long availableQty;

    /** 已完成支付并确认消耗的库存数量。 */
    @TableField("consumed_qty")
    private Long consumedQty;

    /** 已分配给待支付订单的库存数量。 */
    @TableField("frozen_qty")
    private Long frozenQty;

    /** 软删除标记，零表示有效。 */
    @TableField("delete_flag")
    private Integer deleteFlag;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public Long getTotalQty() {
        return totalQty;
    }

    public void setTotalQty(Long totalQty) {
        this.totalQty = totalQty;
    }

    public Long getAvailableQty() {
        return availableQty;
    }

    public void setAvailableQty(Long availableQty) {
        this.availableQty = availableQty;
    }

    public Long getConsumedQty() {
        return consumedQty;
    }

    public void setConsumedQty(Long consumedQty) {
        this.consumedQty = consumedQty;
    }

    public Long getFrozenQty() {
        return frozenQty;
    }

    public void setFrozenQty(Long frozenQty) {
        this.frozenQty = frozenQty;
    }

    public Integer getDeleteFlag() {
        return deleteFlag;
    }

    public void setDeleteFlag(Integer deleteFlag) {
        this.deleteFlag = deleteFlag;
    }
}
