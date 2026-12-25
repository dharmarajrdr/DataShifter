package com.datashifter.pipeline.scheduler.strategy;

import com.datashifter.pipeline.models.WorkerNode;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public class LeastMemoryStrategy implements NodeSelectionStrategy {

    @Override
    public Optional<WorkerNode> selectNode(List<WorkerNode> onlineNodes) {
        if (onlineNodes == null || onlineNodes.isEmpty()) {
            return Optional.empty();
        }
        return onlineNodes.stream()
                .max(Comparator.comparingDouble(LeastMemoryStrategy::freeMemoryRatio)
                        .thenComparingLong(node -> node.getFreeMemoryMb() != null ? node.getFreeMemoryMb() : 0L));
    }

    private static double freeMemoryRatio(WorkerNode node) {
        if (node.getTotalMemoryMb() != null && node.getTotalMemoryMb() > 0 && node.getFreeMemoryMb() != null) {
            return Math.min(1.0, Math.max(0.0, (double) node.getFreeMemoryMb() / node.getTotalMemoryMb()));
        }
        return 0.0;
    }
}
