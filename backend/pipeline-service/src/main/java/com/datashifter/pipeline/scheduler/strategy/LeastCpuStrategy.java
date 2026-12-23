package com.datashifter.pipeline.scheduler.strategy;

import com.datashifter.pipeline.models.WorkerNode;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public class LeastCpuStrategy implements NodeSelectionStrategy {

    @Override
    public Optional<WorkerNode> selectNode(List<WorkerNode> onlineNodes) {
        if (onlineNodes == null || onlineNodes.isEmpty()) {
            return Optional.empty();
        }
        return onlineNodes.stream()
                .min(Comparator.comparingDouble(LeastCpuStrategy::normalizedCpu));
    }

    private static double normalizedCpu(WorkerNode node) {
        if (node.getCpuUsage() == null) {
            return 0.0;
        }
        double rawCpu = node.getCpuUsage() > 1.0 ? node.getCpuUsage() / 100.0 : node.getCpuUsage();
        return Math.min(1.0, Math.max(0.0, rawCpu));
    }
}
