package com.datashifter.pipeline.services.implementations;

import com.datashifter.common.dtos.WorkflowDtos.*;
import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.enums.WorkflowStatus;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.models.*;
import com.datashifter.common.repositories.CommonWorkflowEdgeRepository;
import com.datashifter.common.repositories.CommonWorkflowNodeRepository;
import com.datashifter.common.security.UserContext;
import com.datashifter.connector.repositories.ConnectionRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class WorkflowMapper {

    private final CommonWorkflowNodeRepository nodeRepository;
    private final CommonWorkflowEdgeRepository edgeRepository;
    private final ConnectionRepository connectionRepository;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final WorkflowCanvasHelper canvasHelper;

    public WorkflowResponse toFullResponse(Workflow w) {
        List<WorkflowNode> nodes = nodeRepository.findByWorkflow_Id(w.getId());
        List<WorkflowEdge> edges = edgeRepository.findByWorkflow_Id(w.getId());
        Map<String, Pipeline> pipelineMap = canvasHelper.loadPipelinesMap(nodes);
        WorkflowCanvasHelper.TopologyAnalysis topology = canvasHelper.analyzeTopology(nodes, edges, pipelineMap);

        Map<String, String> connNames = new HashMap<>();
        for (WorkflowNode n : topology.orderedNodes) {
            Pipeline p = pipelineMap.get(n.getPipelineId());
            if (p == null) continue;
            connNames.computeIfAbsent(p.getSourceConnectionId(), cid ->
                    connectionRepository.findById(cid).map(Connection::getName).orElse("Source"));
            connNames.computeIfAbsent(p.getTargetConnectionId(), cid ->
                    connectionRepository.findById(cid).map(Connection::getName).orElse("Target"));
        }

        List<WorkflowNodeResponse> nodeResponses = new ArrayList<>();
        double totalProgressSum = 0.0;
        long totalRowsProcessed = 0L;
        long totalErrorsSkipped = 0L;

        for (WorkflowNode n : topology.orderedNodes) {
            Pipeline p = pipelineMap.get(n.getPipelineId());
            if (p == null) continue;
            String statsKey = "pipeline:" + p.getId() + ":stats";
            Map<Object, Object> stats = redisTemplate.opsForHash().entries(statsKey);

            double progress = getDoubleFromMap(stats, "overallProgress");
            if (p.getStatus() == PipelineStatus.COMPLETED) {
                progress = 100.0;
            }
            long rowsProcessed = getLongFromMap(stats, "rowsProcessed");
            long rowsPerSec = getLongFromMap(stats, "rowsPerSec");
            long errorsSkipped = getLongFromMap(stats, "errorsSkipped");
            String eta = getStringFromMap(stats, "eta");

            totalProgressSum += progress;
            totalRowsProcessed += rowsProcessed;
            totalErrorsSkipped += errorsSkipped;

            List<String> nodeValErrors = null;
            if (p.getValidationErrors() != null && !p.getValidationErrors().isBlank()) {
                try {
                    nodeValErrors = objectMapper.readValue(p.getValidationErrors(), new TypeReference<List<String>>() {});
                } catch (Exception ex) {
                    nodeValErrors = List.of(p.getValidationErrors());
                }
            }

            nodeResponses.add(WorkflowNodeResponse.builder()
                    .id(n.getId())
                    .pipelineId(p.getId())
                    .pipelineName(p.getName())
                    .pipelineCreatedBy(p.getCreatedBy() != null ? p.getCreatedBy().getId() : null)
                    .sourceName(connNames.getOrDefault(p.getSourceConnectionId(), "Source"))
                    .targetName(connNames.getOrDefault(p.getTargetConnectionId(), "Target"))
                    .tableCount(p.getPipelineTables() != null ? p.getPipelineTables().size() : 0)
                    .pipelineStatus(p.getStatus())
                    .positionX(n.getPositionX())
                    .positionY(n.getPositionY())
                    .progress(progress)
                    .rowsProcessed(rowsProcessed)
                    .rowsPerSec(rowsPerSec)
                    .errorsSkipped(errorsSkipped)
                    .eta(eta)
                    .pipelineMode(p.getPipelineMode())
                    .validationErrors(nodeValErrors)
                    .build());
        }

        WorkflowStatus effectiveStatus = resolveEffectiveStatus(w, topology);
        double overallProgress = nodeResponses.isEmpty() ? 0.0 : (totalProgressSum / nodeResponses.size());
        if (effectiveStatus == WorkflowStatus.COMPLETED) {
            overallProgress = 100.0;
        }

        List<WorkflowEdgeResponse> edgeResponses = edges.stream()
                .map(e -> WorkflowEdgeResponse.builder()
                        .id(e.getId())
                        .sourcePipelineId(e.getSourcePipelineId())
                        .targetPipelineId(e.getTargetPipelineId())
                        .onFailureAction(e.getOnFailureAction())
                        .dataValidationEnabled(e.isDataValidationEnabled())
                        .onDataMismatchAction(e.getOnDataMismatchAction())
                        .dataValidationTestCases(deserializeTestCases(e.getDataValidationTestCases()))
                        .dataValidationStatus(e.getDataValidationStatus())
                        .dataValidationResults(deserializeResults(e.getDataValidationResults()))
                        .dataValidationResolvedBy(e.getDataValidationResolvedBy())
                        .dataValidationResolvedAt(e.getDataValidationResolvedAt())
                        .dataValidationRequestedAt(e.getDataValidationRequestedAt())
                        .build())
                .toList();

        AppUser createdBy = w.getCreatedBy();

        return WorkflowResponse.builder()
                .id(w.getId())
                .orgId(w.getOrgId())
                .namespaceId(w.getNamespace() != null ? w.getNamespace().getId() : null)
                .namespaceName(w.getNamespace() != null ? w.getNamespace().getName() : null)
                .name(w.getName())
                .description(w.getDescription())
                .status(effectiveStatus)
                .currentPipelineId(w.getCurrentPipelineId())
                .singleChainReady(topology.singleChainReady)
                .chainCount(topology.chainCount)
                .overallProgress(Math.round(overallProgress * 10.0) / 10.0)
                .totalRowsProcessed(totalRowsProcessed)
                .totalErrorsSkipped(totalErrorsSkipped)
                .validationErrors(topology.validationErrors)
                .nodes(nodeResponses)
                .edges(edgeResponses)
                .ownerName(createdBy != null ? createdBy.getFullName() : "Unknown")
                .creatorId(createdBy != null ? createdBy.getId() : null)
                .approverUserIds(deserializeStringList(w.getApproverUserIds(), createdBy))
                .runnerUserIds(deserializeStringList(w.getRunnerUserIds(), createdBy))
                .editorUserIds(deserializeStringList(w.getEditorUserIds(), createdBy))
                .ownerInitials(computeInitials(createdBy))
                .ownerColor(createdBy != null ? createdBy.getAvatarColor() : "#4F46E5")
                .createdAt(w.getCreatedAt())
                .updatedAt(w.getUpdatedAt())
                .build();
    }

    public WorkflowSummaryResponse toSummaryResponse(Workflow w) {
        List<WorkflowNode> nodes = nodeRepository.findByWorkflow_Id(w.getId());
        List<WorkflowEdge> edges = edgeRepository.findByWorkflow_Id(w.getId());
        Map<String, Pipeline> pipelineMap = canvasHelper.loadPipelinesMap(nodes);
        WorkflowCanvasHelper.TopologyAnalysis topology = canvasHelper.analyzeTopology(nodes, edges, pipelineMap);
        WorkflowStatus effectiveStatus = resolveEffectiveStatus(w, topology);

        List<String> orderedNames = topology.orderedNodes.stream()
                .map(n -> {
                    Pipeline p = pipelineMap.get(n.getPipelineId());
                    return p != null ? p.getName() : n.getPipelineId();
                })
                .toList();

        double totalProgressSum = 0.0;
        for (WorkflowNode n : topology.orderedNodes) {
            Pipeline p = pipelineMap.get(n.getPipelineId());
            if (p == null) continue;
            if (p.getStatus() == PipelineStatus.COMPLETED) {
                totalProgressSum += 100.0;
            } else if (p.getStatus() == PipelineStatus.RUNNING || p.getStatus() == PipelineStatus.PAUSED) {
                String statsKey = "pipeline:" + p.getId() + ":stats";
                Object val = redisTemplate.opsForHash().get(statsKey, "overallProgress");
                if (val != null) {
                    try { totalProgressSum += Double.parseDouble(val.toString()); } catch (NumberFormatException ignored) {}
                }
            }
        }
        double progress = topology.orderedNodes.isEmpty() ? 0.0 : (totalProgressSum / topology.orderedNodes.size());
        if (effectiveStatus == WorkflowStatus.COMPLETED) {
            progress = 100.0;
        }

        AppUser createdBy = w.getCreatedBy();

        return WorkflowSummaryResponse.builder()
                .id(w.getId())
                .name(w.getName())
                .description(w.getDescription())
                .namespaceId(w.getNamespace() != null ? w.getNamespace().getId() : null)
                .namespaceName(w.getNamespace() != null ? w.getNamespace().getName() : null)
                .status(effectiveStatus)
                .pipelineCount(nodes.size())
                .chainCount(topology.chainCount)
                .singleChainReady(topology.singleChainReady)
                .orderedPipelineNames(orderedNames)
                .progress(Math.round(progress * 10.0) / 10.0)
                .ownerName(createdBy != null ? createdBy.getFullName() : "Unknown")
                .creatorId(createdBy != null ? createdBy.getId() : null)
                .approverUserIds(deserializeStringList(w.getApproverUserIds(), createdBy))
                .runnerUserIds(deserializeStringList(w.getRunnerUserIds(), createdBy))
                .editorUserIds(deserializeStringList(w.getEditorUserIds(), createdBy))
                .ownerInitials(computeInitials(createdBy))
                .ownerColor(createdBy != null ? createdBy.getAvatarColor() : "#4F46E5")
                .createdAt(w.getCreatedAt())
                .updatedAt(w.getUpdatedAt())
                .build();
    }

    public WorkflowStatus resolveEffectiveStatus(Workflow w, WorkflowCanvasHelper.TopologyAnalysis topology) {
        WorkflowStatus status = w.getStatus();
        if (status == WorkflowStatus.RUNNING || status == WorkflowStatus.PAUSED) {
            return status;
        }
        if (!topology.singleChainReady) {
            return WorkflowStatus.DRAFT;
        }
        if (status == WorkflowStatus.DRAFT) {
            return WorkflowStatus.READY;
        }
        return status;
    }

    public String computeInitials(AppUser user) {
        if (user == null || user.getFullName() == null || user.getFullName().isBlank()) {
            return "U";
        }
        String[] parts = user.getFullName().trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, 1).toUpperCase();
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1)).toUpperCase();
    }

    public String getStringFromMap(Map<Object, Object> map, String key) {
        Object v = map.get(key);
        return v != null ? v.toString() : "—";
    }

    public long getLongFromMap(Map<Object, Object> map, String key) {
        Object v = map.get(key);
        if (v == null) return 0L;
        try { return Long.parseLong(v.toString()); } catch (NumberFormatException e) { return 0L; }
    }

    public double getDoubleFromMap(Map<Object, Object> map, String key) {
        Object v = map.get(key);
        if (v == null) return 0.0;
        try { return Double.parseDouble(v.toString()); } catch (NumberFormatException e) { return 0.0; }
    }

    public String serializeJson(Object value) {
        if (value == null) return null;
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize data validation JSON", e);
        }
    }

    public List<DataValidationTestCaseDto> deserializeTestCases(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, DataValidationTestCaseDto.class));
        } catch (Exception e) {
            return List.of();
        }
    }

    public List<DataValidationResultDto> deserializeResults(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, DataValidationResultDto.class));
        } catch (Exception e) {
            return List.of();
        }
    }

    public List<String> ensureCreatorIncluded(List<String> ids, String creatorId) {
        List<String> result = new ArrayList<>(ids != null ? ids : List.of());
        if (creatorId != null && !result.contains(creatorId)) {
            result.add(0, creatorId);
        }
        return result;
    }

    public void assertIsWorkflowCreator(Workflow workflow) {
        String currentUserId = UserContext.getCurrentUserId();
        String creatorId = workflow.getCreatedBy() != null ? workflow.getCreatedBy().getId() : null;
        if (creatorId != null && !creatorId.equals(currentUserId)) {
            throw new DatashifterException("Only the workflow creator can modify workflow permissions.");
        }
    }

    public void assertWorkflowPermission(Workflow workflow, String jsonUserIds, String actionLabel) {
        String currentUserId = UserContext.getCurrentUserId();
        List<String> allowed = deserializeStringList(jsonUserIds, workflow.getCreatedBy());
        if (!allowed.contains(currentUserId)) {
            throw new DatashifterException("You are not authorized to " + actionLabel + ".");
        }
    }

    public List<String> deserializeStringList(String json, AppUser creator) {
        if (json == null || json.isBlank()) {
            return creator != null ? List.of(creator.getId()) : List.of();
        }
        try {
            return objectMapper.readValue(json,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, String.class));
        } catch (Exception e) {
            return creator != null ? List.of(creator.getId()) : List.of();
        }
    }
}
