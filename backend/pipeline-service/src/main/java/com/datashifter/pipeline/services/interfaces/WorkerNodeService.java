package com.datashifter.pipeline.services.interfaces;

import com.datashifter.pipeline.dtos.WorkerNodeDtos.*;

import java.util.List;
import java.util.UUID;

public interface WorkerNodeService {
    WorkerNodeResponse registerNode(RegisterWorkerNodeRequest request);
    List<WorkerNodeResponse> listNodes();
    WorkerNodeResponse updateHeartbeat(UUID id, HeartbeatRequest request);
    void deleteNode(UUID id);
}
