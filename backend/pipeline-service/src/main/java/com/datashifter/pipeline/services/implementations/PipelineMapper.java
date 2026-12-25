package com.datashifter.pipeline.services.implementations;

import com.datashifter.common.dtos.PipelineDtos.*;
import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.enums.TableMappingType;
import com.datashifter.common.enums.TransformFunction;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.exceptions.ResourceNotFoundException;
import com.datashifter.common.models.*;
import com.datashifter.common.repositories.CommonWorkflowNodeRepository;
import com.datashifter.common.security.UserContext;
import com.datashifter.pipeline.repositories.PipelineRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class PipelineMapper {

    private final PipelineRepository repository;
    private final CommonWorkflowNodeRepository workflowNodeRepository;
    private final MappingService mappingService;
    private final StringRedisTemplate redisTemplate;

    public Pipeline findEntity(String id) {
        Pipeline pipeline = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Pipeline", id));
        String currentOrgId = UserContext.getCurrentOrgId();
        if (currentOrgId != null && pipeline.getCreatedBy() != null
                && pipeline.getCreatedBy().getOrganization() != null
                && !currentOrgId.equals(pipeline.getCreatedBy().getOrganization().getId())) {
            throw new DatashifterException("Pipeline not found or access denied");
        }
        return pipeline;
    }

    /**
     * Determine mapping type based on number of target tables.
     * 1 target = ONE_TO_ONE, multiple targets = ONE_TO_MANY
     */
    public TableMappingType determineMappingType(int targetCount) {
        if (targetCount <= 1) return TableMappingType.ONE_TO_ONE;
        return TableMappingType.ONE_TO_MANY;
    }

    /**
     * Convert Pipeline entity to full response including table details.
     */
    public PipelineResponse toResponse(Pipeline e) {
        List<PipelineTableResponse> tableResponses = e.getPipelineTables().stream()
                .sorted(Comparator.comparing(PipelineTable::getExecutionOrder))
                .map(pt -> PipelineTableResponse.builder()
                        .id(pt.getId())
                        .sourceTable(pt.getSourceTable())
                        .sourceSchemaSql(pt.getSourceSchemaSql())
                        .executionOrder(pt.getExecutionOrder())
                        .mappingType(pt.getMappingType())
                        .targetMappings(pt.getTargetTableMappings().stream()
                                .map(ttm -> TargetTableMappingResponse.builder()
                                        .id(ttm.getId())
                                        .targetTable(ttm.getTargetTable())
                                        .writeMode(ttm.getWriteMode())
                                        .columnMappings(ttm.getColumnMappings().stream()
                                                .map(cm -> ColumnMappingResponse.builder()
                                                        .id(cm.getId())
                                                        .sourceColumn(cm.getSourceColumn())
                                                        .sourceType(cm.getSourceType())
                                                        .targetColumn(cm.getTargetColumn())
                                                        .targetType(cm.getTargetType())
                                                        .mappingOrder(cm.getMappingOrder())
                                                        .defaultValue(cm.getDefaultValue())
                                                        .transformations(cm.getTransformations().stream()
                                                                .map(t -> TransformationResponse.builder()
                                                                        .id(t.getId())
                                                                        .functionName(t.getFunctionName())
                                                                        .arguments(t.getArguments())
                                                                        .executionOrder(t.getExecutionOrder())
                                                                        .build())
                                                                .toList())
                                                        .build())
                                                .toList())
                                        .build())
                                .toList())
                        .filters(pt.getFilters().stream()
                                .map(f -> FilterResponse.builder()
                                        .id(f.getId())
                                        .columnName(f.getColumnName())
                                        .operator(f.getOperator())
                                        .value(f.getValue())
                                        .logicalOperator(f.getLogicalOperator())
                                        .filterOrder(f.getFilterOrder())
                                        .build())
                                .toList())
                        .build())
                .toList();

        var nodeOpt = workflowNodeRepository.findByPipelineIdWithWorkflow(e.getId());
        String workflowId = nodeOpt.map(n -> n.getWorkflow().getId()).orElse(null);
        String workflowName = nodeOpt.map(n -> n.getWorkflow().getName()).orElse(null);

        return PipelineResponse.builder()
                .id(e.getId()).name(e.getName()).description(e.getDescription())
                .namespaceId(e.getNamespace() != null ? e.getNamespace().getId() : null)
                .namespaceName(e.getNamespace() != null ? e.getNamespace().getName() : null)
                .sourceConnectionId(e.getSourceConnectionId()).targetConnectionId(e.getTargetConnectionId())
                .sourceAdapterId(e.getSourceAdapterId()).targetAdapterId(e.getTargetAdapterId())
                .sourceConfig(e.getSourceConfig()).targetConfig(e.getTargetConfig())
                .status(e.getStatus()).chunkSize(e.getChunkSize()).defaultWriteMode(e.getDefaultWriteMode())
                .ignoreExceptions(e.getIgnoreExceptions()).maxErrorThreshold(e.getMaxErrorThreshold())
                .logSourceRow(e.getLogSourceRow())
                .sourcePoolSize(e.getSourcePoolSize()).targetPoolSize(e.getTargetPoolSize())
                .previewInflightRecords(e.getPreviewInflightRecords())
                .clearLogsOnStart(e.getClearLogsOnStart() != null ? e.getClearLogsOnStart() : true)
                .dlqEnabled(e.getDlqEnabled() != null ? e.getDlqEnabled() : false)
                .dlqTtlHours(e.getDlqTtlHours() != null ? e.getDlqTtlHours() : 168)
                .clearDlqOnStart(e.getClearDlqOnStart() != null ? e.getClearDlqOnStart() : false)
                .dlqWebhookChannelId(e.getDlqWebhookChannelId())
                .pipelineMode(e.getPipelineMode())
                .cdcDirectoryPath(e.getCdcDirectoryPath())
                .cdcFilePattern(e.getCdcFilePattern())
                .cdcStartingScn(e.getCdcStartingScn())
                .cdcLogType(e.getCdcLogType())
                .cdcFlushIntervalMs(e.getCdcFlushIntervalMs())
                .cdcBatchSize(e.getCdcBatchSize())
                .tables(tableResponses)
                .validationErrors(mappingService.parseValidationErrors(e.getValidationErrors()))
                .workflowId(workflowId)
                .workflowName(workflowName)
                .createdAt(e.getCreatedAt()).updatedAt(e.getUpdatedAt())
                .build();
    }

    public PipelineSummaryResponse toSummaryResponse(Pipeline e) {
        AppUser createdBy = e.getCreatedBy();

        double progress = 0.0;
        if (e.getStatus() == PipelineStatus.COMPLETED) {
            progress = 100.0;
        } else if (e.getStatus() == PipelineStatus.RUNNING || e.getStatus() == PipelineStatus.PAUSED) {
            String statsKey = "pipeline:" + e.getId() + ":stats";
            String val = (String) redisTemplate.opsForHash().get(statsKey, "overallProgress");
            if (val != null) {
                try { progress = Double.parseDouble(val); } catch (NumberFormatException ignored) {}
            }
        }

        var nodeOpt = workflowNodeRepository.findByPipelineIdWithWorkflow(e.getId());
        String workflowId = nodeOpt.map(n -> n.getWorkflow().getId()).orElse(null);
        String workflowName = nodeOpt.map(n -> n.getWorkflow().getName()).orElse(null);

        return PipelineSummaryResponse.builder()
                .id(e.getId()).name(e.getName()).status(e.getStatus())
                .sourceConnectionId(e.getSourceConnectionId())
                .targetConnectionId(e.getTargetConnectionId())
                .sourceAdapterId(e.getSourceAdapterId())
                .targetAdapterId(e.getTargetAdapterId())
                .pipelineMode(e.getPipelineMode())
                .progress(progress)
                .validationErrors(mappingService.parseValidationErrors(e.getValidationErrors()))
                .tableCount(e.getPipelineTables().size()).createdAt(e.getCreatedAt())
                .namespaceId(e.getNamespace() != null ? e.getNamespace().getId() : null)
                .namespaceName(e.getNamespace() != null ? e.getNamespace().getName() : null)
                .ownerName(createdBy != null ? createdBy.getFullName() : "Unknown")
                .ownerColor(createdBy != null ? createdBy.getAvatarColor() : "#000000")
                .workflowId(workflowId)
                .workflowName(workflowName)
                .build();
    }

    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();

    public void applyMappings(Pipeline entity, List<PipelineTableRequest> tables) {
        Map<String, String> existingSqlByTable = new HashMap<>();
        for (PipelineTable existing : entity.getPipelineTables()) {
            if (existing.getSourceSchemaSql() != null && !existing.getSourceSchemaSql().isBlank()) {
                existingSqlByTable.put(existing.getSourceTable(), existing.getSourceSchemaSql());
            }
        }
        entity.getPipelineTables().clear();

        if (tables != null) {
            for (PipelineTableRequest tReq : tables) {
                String ddl = (tReq.getSourceSchemaSql() != null && !tReq.getSourceSchemaSql().isBlank())
                        ? tReq.getSourceSchemaSql()
                        : existingSqlByTable.get(tReq.getSourceTable());
                PipelineTable pt = PipelineTable.builder()
                        .pipeline(entity)
                        .sourceTable(tReq.getSourceTable())
                        .sourceSchemaSql(ddl)
                        .executionOrder(tReq.getExecutionOrder())
                        .mappingType(tReq.getMappingType() != null ? tReq.getMappingType() : TableMappingType.ONE_TO_ONE)
                        .build();

                if (tReq.getTargetMappings() != null) {
                    for (TargetTableMappingRequest ttReq : tReq.getTargetMappings()) {
                        TargetTableMapping ttm = TargetTableMapping.builder()
                                .pipelineTable(pt)
                                .targetTable(ttReq.getTargetTable())
                                .writeMode(ttReq.getWriteMode() != null ? ttReq.getWriteMode() : entity.getDefaultWriteMode())
                                .build();

                        if (ttReq.getColumnMappings() != null) {
                            for (ColumnMappingRequest cmReq : ttReq.getColumnMappings()) {
                                ColumnMapping cm = ColumnMapping.builder()
                                        .targetTableMapping(ttm)
                                        .sourceColumn(cmReq.getSourceColumn())
                                        .sourceType(cmReq.getSourceType())
                                        .targetColumn(cmReq.getTargetColumn())
                                        .targetType(cmReq.getTargetType())
                                        .mappingOrder(cmReq.getMappingOrder())
                                        .defaultValue(cmReq.getDefaultValue())
                                        .build();

                                if (cmReq.getTransformations() != null) {
                                    for (TransformationRequest trReq : cmReq.getTransformations()) {
                                        cm.getTransformations().add(Transformation.builder()
                                                .columnMapping(cm)
                                                .functionName(trReq.getFunctionName())
                                                .arguments(sanitizeTransformationArguments(trReq.getFunctionName(), trReq.getArguments()))
                                                .executionOrder(trReq.getExecutionOrder())
                                                .build());
                                    }
                                }
                                ttm.getColumnMappings().add(cm);
                            }
                        }
                        pt.getTargetTableMappings().add(ttm);
                    }
                }

                if (tReq.getFilters() != null) {
                    for (FilterRequest fReq : tReq.getFilters()) {
                        pt.getFilters().add(Filter.builder()
                                .pipelineTable(pt)
                                .columnName(fReq.getColumnName())
                                .operator(fReq.getOperator())
                                .value(fReq.getValue())
                                .logicalOperator(fReq.getLogicalOperator())
                                .filterOrder(fReq.getFilterOrder())
                                .build());
                    }
                }

                entity.getPipelineTables().add(pt);
            }
        }

        entity.setStatus(PipelineStatus.NOT_VALIDATED);
        entity.setValidationErrors(null);
    }

    private String sanitizeTransformationArguments(TransformFunction fn, String rawArgs) {
        if (rawArgs == null || rawArgs.isBlank()) {
            return rawArgs;
        }
        String trimmed = rawArgs.trim();
        if (fn == TransformFunction.UDF || (trimmed.startsWith("{") && trimmed.endsWith("}"))) {
            try {
                Map<String, Object> parsed = JSON_MAPPER.readValue(
                        trimmed, new TypeReference<LinkedHashMap<String, Object>>() {});
                parsed.remove("udfId");
                return JSON_MAPPER.writeValueAsString(parsed);
            } catch (Exception ignored) {
            }
        }
        return rawArgs;
    }
}
