package com.corey.mall.orderinventory.order.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.corey.mall.orderinventory.order.persistence.entity.OrderEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface OrderMapper extends BaseMapper<OrderEntity> {

    @Select("select * from t_order where order_code = #{orderCode} for update")
    OrderEntity selectByOrderCodeForUpdate(String orderCode);

    /** 按创建时间查询一批已超过支付期限的待支付订单号。 */
    @Select("""
            select order_code
            from t_order
            where order_status = 0
              and delete_flag = 0
              and create_time <= #{expiredBefore}
            order by create_time asc
            limit #{batchSize}
            """)
    List<String> selectExpiredPendingOrderCodes(@Param("expiredBefore") LocalDateTime expiredBefore,
                                                @Param("batchSize") int batchSize);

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
