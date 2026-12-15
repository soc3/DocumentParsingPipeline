package com.ey.documentparsingpipeline.service;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class PipelineMetrics {
    private final MeterRegistry registry;

    public PipelineMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public void increment(String metric) {
        registry.counter(metric).increment();
    }

    public void add(String metric, double amount) {
        registry.counter(metric).increment(amount);
    }
}
