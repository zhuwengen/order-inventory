package com.corey.mall.orderinventory.order.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.corey.mall.orderinventory.order.persistence.entity.OrderEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface OrderMapper extends BaseMapper<OrderEntity> {

    @Select("select * from t_order where order_code = #{orderCode} for update")
    OrderEntity selectByOrderCodeForUpdate(String orderCode);

    /** 仅当订单仍待支付时，将其条件更新为已取消。 */
    @Update("""
            update t_order
            set order_status = 2
            where order_code = #{orderCode} and order_status = 0 and delete_flag = 0
            """)
    int markCancelled(@Param("orderCode") String orderCode);

    @Update("""
            update t_order
            set order_status = 1, payment_id = #{paymentId}, pay_time = #{paidAt}
            where order_code = #{orderCode} and order_status = 0 and delete_flag = 0
            """)
    int markPaid(@Param("orderCode") String orderCode, @Param("paymentId") Long paymentId,
                 @Param("paidAt") LocalDateTime paidAt);
}
