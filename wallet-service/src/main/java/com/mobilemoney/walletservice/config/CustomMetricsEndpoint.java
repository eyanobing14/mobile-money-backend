// [file name]: CustomMetricsEndpoint.java
package com.mobilemoney.walletservice.config;

import com.mobilemoney.walletservice.aspect.MonitoringAspect;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
@Endpoint(id = "wallet-metrics")
@RequiredArgsConstructor
public class CustomMetricsEndpoint {

    private final MonitoringAspect monitoringAspect;

    @ReadOperation
    public Map<String, Object> walletMetrics() {
        Map<String, Object> metrics = new HashMap<>();

        // Métriques générales
        metrics.put("total_transactions", monitoringAspect.getTotalTransactions());
        metrics.put("total_volume_bif", monitoringAspect.getTotalVolume());

        // Métriques par méthode
        Map<String, Object> methodMetrics = new HashMap<>();
        monitoringAspect.getMetrics().forEach((method, metric) -> {
            Map<String, Object> methodData = new HashMap<>();
            methodData.put("call_count", metric.getCallCount());
            methodData.put("error_count", metric.getErrorCount());
            methodData.put("average_time_ms", Math.round(metric.getAverageTime() * 100) / 100.0);
            methodData.put("max_time_ms", metric.getMaxTime());
            methodData.put("error_rate", Math.round(metric.getErrorRate() * 10000) / 100.0);
            methodMetrics.put(method, methodData);
        });

        metrics.put("method_metrics", methodMetrics);

        return metrics;
    }
}