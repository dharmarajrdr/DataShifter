package com.datashifter.pipeline.scheduler.strategy;

import com.datashifter.pipeline.models.WorkerNode;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public class LeastAppsStrategy implements NodeSelectionStrategy {

    @Override
    public Optional<WorkerNode> selectNode(List<WorkerNode> onlineNodes) {
        if (onlineNodes == null || onlineNodes.isEmpty()) {
            return Optional.empty();
        }
        return onlineNodes.stream()
                .min(Comparator.comparingInt(node ->
                        node.getActivePipelines() != null ? node.getActivePipelines() : 0));
    }
}
