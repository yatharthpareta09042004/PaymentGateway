package com.example.paymentaggregator.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StatsResponse {

    private long total;
    private long successCount;
    private long failedCount;
    private double successRate;
    private Map<String, Long> perGateway;
}
