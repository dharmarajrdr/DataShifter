package com.datashifter.pipeline.services.implementations;

import com.datashifter.pipeline.dtos.DeploymentGroupDtos.DeploymentGroupResponse;
import com.datashifter.pipeline.dtos.WorkerNodeDtos.WorkerNodeResponse;
import com.datashifter.pipeline.models.DeploymentGroup;
import com.datashifter.pipeline.models.WorkerNode;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

@Component
public class DeploymentMapper {

    public WorkerNodeResponse toWorkerNodeResponse(WorkerNode node) {
        return WorkerNodeResponse.builder()
                .id(node.getId())
                .name(node.getName())
                .host(node.getHost())
                .port(node.getPort())
                .status(node.getStatus())
                .cpuUsage(node.getCpuUsage())
                .freeMemoryMb(node.getFreeMemoryMb())
                .totalMemoryMb(node.getTotalMemoryMb())
                .activePipelines(node.getActivePipelines())
                .lastHeartbeat(node.getLastHeartbeat())
                .createdAt(node.getCreatedAt())
                .updatedAt(node.getUpdatedAt())
                .build();
    }

    public DeploymentGroupResponse toDeploymentGroupResponse(DeploymentGroup group) {
        List<WorkerNodeResponse> nodeResponses = group.getNodes().stream()
                .map(this::toWorkerNodeResponse)
                .sorted(Comparator.comparing(WorkerNodeResponse::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();

        return DeploymentGroupResponse.builder()
                .id(group.getId())
                .name(group.getName())
                .description(group.getDescription())
                .isDefault(group.isDefault())
                .communicationMode(group.getCommunicationMode())
                .selectionStrategy(group.getSelectionStrategy())
                .maxCpuPercent(group.getMaxCpuPercent())
                .minFreeMemoryPercent(group.getMinFreeMemoryPercent())
                .nodes(nodeResponses)
                .createdAt(group.getCreatedAt())
                .updatedAt(group.getUpdatedAt())
                .build();
    }
}
