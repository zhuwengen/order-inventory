package com.corey.mall.orderinventory.common.metrics;

import com.alibaba.druid.pool.DruidDataSource;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.function.ToDoubleFunction;

@Configuration
class DruidMetricsConfiguration {

    @Bean
    MeterBinder druidPoolMetrics(DruidDataSource dataSource) {
        return registry -> {
            String pool = dataSource.getName() == null ? "druid" : dataSource.getName();
            registerGauge(registry, "druid.connections.active", pool,
                    dataSource, DruidDataSource::getActiveCount);
            registerGauge(registry, "druid.connections.idle", pool,
                    dataSource, DruidDataSource::getPoolingCount);
            registerGauge(registry, "druid.connections.max", pool,
                    dataSource, DruidDataSource::getMaxActive);
            registerGauge(registry, "druid.connections.waiting", pool,
                    dataSource, DruidDataSource::getWaitThreadCount);
            registerGauge(registry, "druid.wait.count", pool,
                    dataSource, DruidDataSource::getNotEmptyWaitCount);
            registerGauge(registry, "druid.wait.millis", pool,
                    dataSource, DruidDataSource::getNotEmptyWaitMillis);
        };
    }

    private static void registerGauge(
            MeterRegistry registry,
            String name,
            String pool,
            DruidDataSource dataSource,
            ToDoubleFunction<DruidDataSource> valueFunction) {
        Gauge.builder(name, dataSource, valueFunction)
                .tag("pool", pool)
                .register(registry);
    }
}
