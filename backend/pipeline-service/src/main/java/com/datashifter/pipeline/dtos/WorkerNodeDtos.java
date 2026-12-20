package com.datashifter.pipeline.dtos;

import com.datashifter.pipeline.models.WorkerNodeStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

public class WorkerNodeDtos {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RegisterWorkerNodeRequest {
        @NotBlank(message = "Worker node name is required")
        private String name;

        @NotBlank(message = "Host is required")
        private String host;

        @NotNull(message = "Port is required")
        @Min(value = 1, message = "Port must be between 1 and 65535")
        @Max(value = 65535, message = "Port must be between 1 and 65535")
        private Integer port;

        private String authToken;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HeartbeatRequest {
        private Double cpuUsage;
        private Long freeMemoryMb;
        private Long totalMemoryMb;
        private Integer activePipelines;
        private WorkerNodeStatus status;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class WorkerNodeResponse {
        private UUID id;
        private String name;
        private String host;
        private Integer port;
        private WorkerNodeStatus status;
        private Double cpuUsage;
        private Long freeMemoryMb;
        private Long totalMemoryMb;
        private Integer activePipelines;
        private Instant lastHeartbeat;
        private Instant createdAt;
        private Instant updatedAt;
    }
}
