package com.corey.mall.orderinventory.order.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.corey.mall.orderinventory.order.persistence.entity.SkuEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface SkuMapper extends BaseMapper<SkuEntity> {

    /** 只读取展示需要的可用数量和数据库中存储的原始编码，找不到商品时返回空。 */
    @Select("select sku, available_qty as availableQty from t_sku where sku = #{sku} and delete_flag = 0")
    SkuEntity findAvailableStock(@Param("sku") String sku);

    /** 补货同步增加总量与可用量，不影响已冻结和已消耗的库存。 */
    @Update("""
            update t_sku set total_qty = total_qty + #{quantity}, available_qty = available_qty + #{quantity}
            where sku = #{sku} and delete_flag = 0 and #{quantity} > 0
            """)
    int restock(@Param("sku") String sku, @Param("quantity") int quantity);

    /**
     * 创建待支付订单时，将可用库存原子转为冻结库存；库存尚未实际消耗。
     * 条件判断与字段更新置于同一条 SQL 中，避免并发下超卖。
     */
    @Update("""
            update t_sku
            set available_qty = available_qty - #{quantity},
                frozen_qty = frozen_qty + #{quantity}
            where sku = #{sku}
              and delete_flag = 0
              and available_qty >= #{quantity}
            """)
    int freezeAvailableQuantity(@Param("sku") String sku, @Param("quantity") int quantity);

    @Update("""
            update t_sku
            set frozen_qty = frozen_qty - #{quantity},
                consumed_qty = consumed_qty + #{quantity}
            where sku = #{sku}
              and delete_flag = 0
              and frozen_qty >= #{quantity}
            """)
    int consumeFrozenQuantity(@Param("sku") String sku, @Param("quantity") int quantity);

    /** 取消待支付订单时，将冻结库存原子转回可用库存。 */
    @Update("""
            update t_sku
            set available_qty = available_qty + #{quantity},
                frozen_qty = frozen_qty - #{quantity}
            where sku = #{sku}
              and delete_flag = 0
              and frozen_qty >= #{quantity}
            """)
    int releaseFrozenQuantity(@Param("sku") String sku, @Param("quantity") int quantity);
}
