package com.datashifter.pipeline.services.interfaces;

import com.datashifter.pipeline.models.WorkerNode;

import java.util.Optional;
import java.util.UUID;

public interface NodeSchedulerService {
    Optional<WorkerNode> selectBestNode(UUID deploymentGroupId);

    Optional<WorkerNode> selectBestNode(UUID deploymentGroupId, String strategy);
}
