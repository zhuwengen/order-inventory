package com.corey.mall.orderinventory.order.persistence.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/** 只记录未完成的缓存删除任务。时间比较统一使用 MySQL 时钟。 */
@Mapper
public interface StockEvictionMapper {

    /** 到期扫描只取任务号和商品编码，不读取或覆盖库存值。 */
    record DueTask(String taskId, String sku) {
    }

    /** 确与库存变更共用事务。留出两秒供首次删除和认，进程退出也能重新领取。 */
    @Insert("""
            insert into t_stock_cache_eviction(task_id, sku, next_retry_at)
            values (#{id}, #{sku}, timestampadd(second, 2, current_timestamp(3)))
            """)
    int enqueue(@Param("id") String id, @Param("sku") String sku);

    /** 按到期时间分批读取，扫描期间不持有数据库行锁。 */
    @Select("""
            select task_id as taskId, sku from t_stock_cache_eviction
            where next_retry_at <= current_timestamp(3)
            order by next_retry_at, task_id limit 20
            """)
    List<DueTask> findDue();

    /** 条件更新避免多实例同时领取。先约定下一次重试时间，工作线程中断后也不会永久卡住。 */
    @Update("""
            update t_stock_cache_eviction
            set next_retry_at = timestampadd(second,
                    case retry_count when 0 then 4 when 1 then 8 when 2 then 16 when 3 then 32 else 60 end,
                    current_timestamp(3)),
                retry_count = retry_count + 1
            where task_id = #{id} and next_retry_at <= current_timestamp(3)
            """)
    int claim(@Param("id") String id);

    /** 只确认本次变更，重复确认或迟到确认不影响相同 SKU 的其他任务。 */
    @Delete("delete from t_stock_cache_eviction where task_id = #{id}")
    int complete(@Param("id") String id);
}
