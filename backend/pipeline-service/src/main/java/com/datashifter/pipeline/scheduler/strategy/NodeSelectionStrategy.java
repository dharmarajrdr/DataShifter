package com.datashifter.pipeline.scheduler.strategy;

import com.datashifter.pipeline.models.WorkerNode;

import java.util.List;
import java.util.Optional;

public interface NodeSelectionStrategy {
    Optional<WorkerNode> selectNode(List<WorkerNode> onlineNodes);
}
