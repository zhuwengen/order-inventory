package com.corey.mall.orderinventory.order.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.corey.mall.orderinventory.order.persistence.entity.PaymentEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface PaymentMapper extends BaseMapper<PaymentEntity> {

    @Update("""
            update t_payment
            set process_status = 'COMPLETED', processed_at = #{processedAt},
                attempt_count = attempt_count + 1,
                last_error_code = null, last_error_message = null
            where id = #{id} and process_status = 'PROCESSING'
            """)
    int markCompleted(@Param("id") Long id, @Param("processedAt") LocalDateTime processedAt);

    @Update("""
            update t_payment
            set process_status = 'MANUAL_REQUIRED', manual_required_at = #{updatedAt},
                attempt_count = attempt_count + 1,
                last_error_code = #{errorCode}, last_error_message = #{errorMessage}
            where id = #{id} and process_status = 'PROCESSING'
            """)
    int markManualRequired(@Param("id") Long id, @Param("updatedAt") LocalDateTime updatedAt,
                           @Param("errorCode") String errorCode, @Param("errorMessage") String errorMessage);
}
