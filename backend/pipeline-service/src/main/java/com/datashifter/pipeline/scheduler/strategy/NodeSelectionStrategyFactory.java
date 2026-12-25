package com.datashifter.pipeline.scheduler.strategy;

import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;

@Component
public class NodeSelectionStrategyFactory {

    public static final String LEAST_APPS = "LEAST_APPS";
    public static final String LEAST_CPU = "LEAST_CPU";
    public static final String LEAST_MEMORY = "LEAST_MEMORY";
    public static final String WEIGHTED_LOAD = "WEIGHTED_LOAD";

    private final Map<String, NodeSelectionStrategy> strategies = Map.of(
            LEAST_APPS, new LeastAppsStrategy(),
            LEAST_CPU, new LeastCpuStrategy(),
            LEAST_MEMORY, new LeastMemoryStrategy(),
            WEIGHTED_LOAD, new WeightedLoadStrategy()
    );

    public NodeSelectionStrategy getStrategy(String strategyName) {
        if (strategyName == null || strategyName.isBlank()) {
            return strategies.get(WEIGHTED_LOAD);
        }
        return strategies.getOrDefault(
                strategyName.trim().toUpperCase(Locale.ROOT),
                strategies.get(WEIGHTED_LOAD)
        );
    }
}
