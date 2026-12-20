package com.datashifter.execution.controllers;

import com.datashifter.execution.services.WorkerHeartbeatService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/worker")
@RequiredArgsConstructor
public class WorkerIdentityController {

    private final WorkerHeartbeatService workerHeartbeatService;

    @GetMapping("/identity")
    public Map<String, String> identity() {
        return Map.of(
                "service", "execution-engine",
                "nodeId", workerHeartbeatService.getNodeId()
        );
    }
}
