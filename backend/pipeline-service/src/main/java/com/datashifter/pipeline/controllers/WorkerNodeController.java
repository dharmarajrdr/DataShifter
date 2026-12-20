package com.datashifter.pipeline.controllers;

import com.datashifter.common.dtos.ApiResponse;
import com.datashifter.pipeline.dtos.WorkerNodeDtos.*;
import com.datashifter.pipeline.services.interfaces.WorkerNodeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/worker-nodes")
@RequiredArgsConstructor
public class WorkerNodeController {

    private final WorkerNodeService workerNodeService;

    @GetMapping
    public ApiResponse<List<WorkerNodeResponse>> listNodes() {
        return ApiResponse.success(workerNodeService.listNodes());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<WorkerNodeResponse> registerNode(@Valid @RequestBody RegisterWorkerNodeRequest request) {
        return ApiResponse.success(workerNodeService.registerNode(request), "Worker node registered");
    }

    @PostMapping("/{id}/heartbeat")
    public ApiResponse<WorkerNodeResponse> updateHeartbeat(
            @PathVariable UUID id,
            @RequestBody(required = false) HeartbeatRequest request) {
        HeartbeatRequest payload = request != null ? request : new HeartbeatRequest();
        return ApiResponse.success(workerNodeService.updateHeartbeat(id, payload), "Heartbeat updated");
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteNode(@PathVariable UUID id) {
        workerNodeService.deleteNode(id);
    }
}
