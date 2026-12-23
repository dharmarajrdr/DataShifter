package com.datashifter.pipeline.dtos;

import com.datashifter.pipeline.dtos.WorkerNodeDtos.WorkerNodeResponse;
import com.datashifter.pipeline.models.CommunicationMode;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class DeploymentGroupDtos {

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateDeploymentGroupRequest {
        @NotBlank(message = "Deployment group name is required")
        private String name;

        private String description;

        private CommunicationMode communicationMode;

        private Set<UUID> nodeIds;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateDeploymentGroupRequest {
        private String name;
        private String description;
        private CommunicationMode communicationMode;
        private Set<UUID> nodeIds;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateDeploymentGroupSettingsRequest {
        private String selectionStrategy;
        private Double maxCpuPercent;
        private Double minFreeMemoryPercent;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DeploymentGroupResponse {
        private UUID id;
        private String name;
        private String description;
        private boolean isDefault;
        private CommunicationMode communicationMode;
        private String selectionStrategy;
        private Double maxCpuPercent;
        private Double minFreeMemoryPercent;
        private List<WorkerNodeResponse> nodes;
        private Instant createdAt;
        private Instant updatedAt;
    }
}
