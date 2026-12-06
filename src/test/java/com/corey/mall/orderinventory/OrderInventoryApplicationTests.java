package com.corey.mall.orderinventory;

import com.alibaba.druid.pool.DruidDataSource;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class OrderInventoryApplicationTests {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private MeterRegistry meterRegistry;

    @Test
    void contextLoads() {
    }

    @Test
    void usesDruidWithTrainingPoolSize() {
        assertThat(dataSource).isInstanceOf(DruidDataSource.class);
        DruidDataSource druidDataSource = (DruidDataSource) dataSource;
        assertThat(druidDataSource.getMaxActive()).isEqualTo(10);
    }

    @Test
    void exposesDruidPoolMetrics() {
        assertThat(meterRegistry.find("druid.connections.active").gauge()).isNotNull();
        assertThat(meterRegistry.find("druid.connections.idle").gauge()).isNotNull();
        assertThat(meterRegistry.find("druid.connections.max").gauge()).isNotNull();
        assertThat(meterRegistry.find("druid.connections.waiting").gauge()).isNotNull();
    }

}
