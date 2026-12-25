package com.datashifter.pipeline.scheduler.strategy;

import com.datashifter.pipeline.models.WorkerNode;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public class WeightedLoadStrategy implements NodeSelectionStrategy {

    @Override
    public Optional<WorkerNode> selectNode(List<WorkerNode> onlineNodes) {
        if (onlineNodes == null || onlineNodes.isEmpty()) {
            return Optional.empty();
        }
        return onlineNodes.stream()
                .max(Comparator
                        .comparingDouble(WeightedLoadStrategy::computeScore)
                        .thenComparing(Comparator.comparingInt(WeightedLoadStrategy::getActivePipelines).reversed()));
    }

    private static double computeScore(WorkerNode node) {
        double freeMemoryRatio = 0.0;
        if (node.getTotalMemoryMb() != null && node.getTotalMemoryMb() > 0 && node.getFreeMemoryMb() != null) {
            freeMemoryRatio = Math.min(1.0, Math.max(0.0, (double) node.getFreeMemoryMb() / node.getTotalMemoryMb()));
        }

        double cpuRatio = 0.0;
        if (node.getCpuUsage() != null) {
            double rawCpu = node.getCpuUsage() > 1.0 ? node.getCpuUsage() / 100.0 : node.getCpuUsage();
            cpuRatio = Math.min(1.0, Math.max(0.0, rawCpu));
        }

        double appsScore = 1.0 / (1.0 + getActivePipelines(node));

        return freeMemoryRatio * 0.5 + (1.0 - cpuRatio) * 0.35 + appsScore * 0.15;
    }

    private static int getActivePipelines(WorkerNode node) {
        return node.getActivePipelines() != null ? node.getActivePipelines() : 0;
    }
}
