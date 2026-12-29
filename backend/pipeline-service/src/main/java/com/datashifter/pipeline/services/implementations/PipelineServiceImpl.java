package com.datashifter.pipeline.services.implementations;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.datashifter.common.dtos.PipelineDtos.AddTablePairRequest;
import com.datashifter.common.dtos.PipelineDtos.CreatePipelineRequest;
import com.datashifter.common.dtos.PipelineDtos.PipelineActionRequest;
import com.datashifter.common.dtos.PipelineDtos.PipelineExportDto;
import com.datashifter.common.dtos.PipelineDtos.PipelineImportResultDto;
import com.datashifter.common.dtos.PipelineDtos.PipelineResponse;
import com.datashifter.common.dtos.PipelineDtos.PipelineRollbackRequest;
import com.datashifter.common.dtos.PipelineDtos.PipelineRollbackResultDto;
import com.datashifter.common.dtos.PipelineDtos.PipelineSummaryResponse;
import com.datashifter.common.dtos.PipelineDtos.PipelineTableRequest;
import com.datashifter.common.dtos.PipelineDtos.TargetTableMappingRequest;
import com.datashifter.common.dtos.PipelineDtos.UpdatePipelineRequest;
import com.datashifter.common.enums.PipelineMode;
import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.enums.TableMappingType;
import com.datashifter.common.enums.WriteMode;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.exceptions.ResourceNotFoundException;
import com.datashifter.common.models.AppUser;
import com.datashifter.common.models.ColumnMapping;
import com.datashifter.common.models.Filter;
import com.datashifter.common.models.Namespace;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.models.PipelineTable;
import com.datashifter.common.models.TargetTableMapping;
import com.datashifter.common.models.Transformation;
import com.datashifter.common.repositories.CommonWorkflowNodeRepository;
import com.datashifter.common.security.UserContext;
import com.datashifter.common.services.SubscriptionLimitChecker;
import com.datashifter.pipeline.repositories.PipelineRepository;
import com.datashifter.pipeline.services.interfaces.CdcCheckpointService;
import com.datashifter.pipeline.services.interfaces.PipelineService;
import com.datashifter.pipeline.services.interfaces.WorkflowService;
import com.datashifter.pipeline.state.LifecycleState;
import com.datashifter.pipeline.state.LifecycleStateFactory;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
@Service
@RequiredArgsConstructor
@Slf4j
public class PipelineServiceImpl implements PipelineService {

    private final PipelineRepository repository;
    private final EntityManager entityManager;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final com.datashifter.pipeline.repositories.NamespaceRepository namespaceRepository;
    private final StringRedisTemplate redisTemplate;
    private final SubscriptionLimitChecker limitChecker;
    private final MappingService mappingService;
    private final ObjectMapper objectMapper;
    private final com.datashifter.connector.repositories.ConnectionRepository connectionRepository;
    private final CommonWorkflowNodeRepository workflowNodeRepository;
    private final WorkflowService workflowService;
    private final EngineLivenessService engineLivenessService;
    private final PipelineAdapterValidator pipelineAdapterValidator;
    private final PipelineActionHelper pipelineActionHelper;
    private final PipelineImportExportHelper pipelineImportExportHelper;
    private final PipelineMapper pipelineMapper;

    // =========================================================================
    // CREATE — builds PipelineTable + TargetTableMapping entries
    // =========================================================================

    @Override
    @Transactional
    @Tool(description = "Create a new data migration pipeline with sourceConnectionId, targetConnectionId, chunkSize, defaultWriteMode (INSERT, UPSERT, REPLACE, INSERT_IGNORE), and initial source→target table pairs.")
    public PipelineResponse create(
            @ToolParam(description = "Pipeline creation parameters including name, description, namespaceId, sourceConnectionId, targetConnectionId, chunkSize, defaultWriteMode, and tables") CreatePipelineRequest req) {
        // Enforce subscription limit
        String orgId = UserContext.getCurrentOrgId();
        long currentCount = repository.findByOrgId(orgId).size();
        limitChecker.assertCanCreatePipeline(orgId, currentCount);

        // Resolve namespace
        Namespace namespace = null;
        if (req.getNamespaceId() != null && !req.getNamespaceId().isBlank()) {
            namespace = namespaceRepository.findById(req.getNamespaceId()).orElse(null);
        }

        String userId = UserContext.getCurrentUserId();
        AppUser createdBy = entityManager.getReference(AppUser.class, userId);

        Pipeline entity = Pipeline.builder()
                .name(req.getName())
                .description(req.getDescription())
                .namespace(namespace)
                .createdBy(createdBy)
                .sourceConnectionId(req.getSourceConnectionId())
                .targetConnectionId(req.getTargetConnectionId())
                .sourceAdapterId(req.getSourceAdapterId())
                .targetAdapterId(req.getTargetAdapterId())
                .sourceConfig(req.getSourceConfig())
                .targetConfig(req.getTargetConfig())
                .chunkSize(req.getChunkSize() != null ? req.getChunkSize() : 10000)
                .defaultWriteMode(req.getDefaultWriteMode() != null ? req.getDefaultWriteMode() : WriteMode.UPSERT)
                .ignoreExceptions(req.getIgnoreExceptions() != null ? req.getIgnoreExceptions() : false)
                .maxErrorThreshold(req.getMaxErrorThreshold() != null ? req.getMaxErrorThreshold() : 1000)
                .logSourceRow(req.getLogSourceRow() != null ? req.getLogSourceRow() : true)
                .clearLogsOnStart(req.getClearLogsOnStart() != null ? req.getClearLogsOnStart() : true)
                .pipelineMode(req.getPipelineMode() != null ? req.getPipelineMode() : PipelineMode.BATCH)
                .cdcDirectoryPath(req.getCdcDirectoryPath())
                .cdcFilePattern(req.getCdcFilePattern())
                .cdcStartingScn(req.getCdcStartingScn())
                .cdcLogType(req.getCdcLogType() != null ? req.getCdcLogType() : "ORACLE_TRAIL")
                .cdcFlushIntervalMs(req.getCdcFlushIntervalMs() != null ? req.getCdcFlushIntervalMs() : 200)
                .cdcBatchSize(req.getCdcBatchSize() != null ? req.getCdcBatchSize() : 500)
                .status(req.getStatus() == PipelineStatus.DRAFT ? PipelineStatus.DRAFT : PipelineStatus.NOT_VALIDATED)
                .build();

        // Create PipelineTable entries for each source table
        if (req.getTables() != null) {
            List<String> targetTableNames = req.getTargetTables() != null ? req.getTargetTables() : List.of();

            for (PipelineTableRequest tReq : req.getTables()) {
                PipelineTable pt = PipelineTable.builder()
                        .pipeline(entity)
                        .sourceTable(tReq.getSourceTable())
                        .sourceSchemaSql(tReq.getSourceSchemaSql())
                        .executionOrder(tReq.getExecutionOrder())
                        .mappingType(pipelineMapper.determineMappingType(targetTableNames.size()))
                        .build();

                // Create TargetTableMapping for each selected target table
                // This creates the source→target pairs that the user will later map columns for
                if (tReq.getTargetMappings() != null && !tReq.getTargetMappings().isEmpty()) {
                    // If frontend sent explicit target mappings, use those
                    for (TargetTableMappingRequest ttReq : tReq.getTargetMappings()) {
                        TargetTableMapping ttm = TargetTableMapping.builder()
                                .pipelineTable(pt)
                                .targetTable(ttReq.getTargetTable())
                                .writeMode(ttReq.getWriteMode() != null ? ttReq.getWriteMode() : entity.getDefaultWriteMode())
                                .build();
                        pt.getTargetTableMappings().add(ttm);
                    }
                } else if (!targetTableNames.isEmpty()) {
                    // Otherwise, create empty TargetTableMapping for each selected target table
                    for (String targetTable : targetTableNames) {
                        TargetTableMapping ttm = TargetTableMapping.builder()
                                .pipelineTable(pt)
                                .targetTable(targetTable)
                                .writeMode(entity.getDefaultWriteMode())
                                .build();
                        pt.getTargetTableMappings().add(ttm);
                    }
                }

                entity.getPipelineTables().add(pt);
            }
        }

        entity = repository.save(entity);
        log.info("Pipeline created: {} with {} source tables × {} target mappings",
                entity.getName(), entity.getPipelineTables().size(),
                entity.getPipelineTables().stream().mapToInt(pt -> pt.getTargetTableMappings().size()).sum());

        return pipelineMapper.toResponse(entity);
    }

    // =========================================================================
    // UPDATE
    // =========================================================================

    @Override
    @Transactional
    @Tool(description = "Update an existing pipeline's settings (name, description, chunkSize, defaultWriteMode, ignoreExceptions, maxErrorThreshold, logSourceRow, sourcePoolSize, targetPoolSize, tableWriteModeOverrides) by pipeline ID.")
    public PipelineResponse update(
            @ToolParam(description = "The unique ID of the pipeline to update") String id,
            @ToolParam(description = "Updated pipeline settings") UpdatePipelineRequest req) {
        Pipeline entity = pipelineMapper.findEntity(id);

        LifecycleState state = LifecycleStateFactory.fromPipelineStatus(entity.getStatus());
        if (!state.canEdit()) {
            throw new IllegalStateException("Cannot edit pipeline while in state: " + state.getName());
        }

        if (req.getName() != null) entity.setName(req.getName());
        if (req.getDescription() != null) entity.setDescription(req.getDescription());
        if (req.getNamespaceId() != null) {
            entity.setNamespace(req.getNamespaceId().isBlank() ? null : namespaceRepository.findById(req.getNamespaceId()).orElse(null));
        }
        if (req.getSourceConnectionId() != null) entity.setSourceConnectionId(req.getSourceConnectionId());
        if (req.getTargetConnectionId() != null) entity.setTargetConnectionId(req.getTargetConnectionId());
        if (req.getSourceAdapterId() != null) entity.setSourceAdapterId(req.getSourceAdapterId());
        if (req.getTargetAdapterId() != null) entity.setTargetAdapterId(req.getTargetAdapterId());
        if (req.getSourceConfig() != null) entity.setSourceConfig(req.getSourceConfig());
        if (req.getTargetConfig() != null) entity.setTargetConfig(req.getTargetConfig());
        if (req.getChunkSize() != null) entity.setChunkSize(req.getChunkSize());
        if (req.getDefaultWriteMode() != null) entity.setDefaultWriteMode(req.getDefaultWriteMode());
        if (req.getIgnoreExceptions() != null) entity.setIgnoreExceptions(req.getIgnoreExceptions());
        if (req.getMaxErrorThreshold() != null) entity.setMaxErrorThreshold(req.getMaxErrorThreshold());
        if (req.getLogSourceRow() != null) entity.setLogSourceRow(req.getLogSourceRow());
        if (req.getSourcePoolSize() != null) entity.setSourcePoolSize(req.getSourcePoolSize());
        if (req.getTargetPoolSize() != null) entity.setTargetPoolSize(req.getTargetPoolSize());
        if (req.getPreviewInflightRecords() != null) entity.setPreviewInflightRecords(req.getPreviewInflightRecords());
        if (req.getClearLogsOnStart() != null) entity.setClearLogsOnStart(req.getClearLogsOnStart());
        if (req.getDlqEnabled() != null) entity.setDlqEnabled(req.getDlqEnabled());
        if (req.getDlqTtlHours() != null) entity.setDlqTtlHours(req.getDlqTtlHours());
        if (req.getClearDlqOnStart() != null) entity.setClearDlqOnStart(req.getClearDlqOnStart());
        if (req.getDlqWebhookChannelId() != null) entity.setDlqWebhookChannelId(req.getDlqWebhookChannelId().isBlank() ? null : req.getDlqWebhookChannelId());
        if (req.getPipelineMode() != null) entity.setPipelineMode(req.getPipelineMode());
        if (req.getCdcDirectoryPath() != null) entity.setCdcDirectoryPath(req.getCdcDirectoryPath());
        if (req.getCdcFilePattern() != null) entity.setCdcFilePattern(req.getCdcFilePattern());
        if (req.getCdcStartingScn() != null) entity.setCdcStartingScn(req.getCdcStartingScn());
        if (req.getCdcLogType() != null) entity.setCdcLogType(req.getCdcLogType());
        if (req.getCdcFlushIntervalMs() != null) entity.setCdcFlushIntervalMs(req.getCdcFlushIntervalMs());
        if (req.getCdcBatchSize() != null) entity.setCdcBatchSize(req.getCdcBatchSize());
        if (req.getStatus() != null && entity.getStatus() == PipelineStatus.DRAFT) {
            entity.setStatus(req.getStatus());
        }
        if (req.getTables() != null && !req.getTables().isEmpty() && entity.getStatus() == PipelineStatus.DRAFT) {
            entity.getPipelineTables().clear();
            List<String> targetTableNames = req.getTargetTables() != null ? req.getTargetTables() : List.of();
            for (int i = 0; i < req.getTables().size(); i++) {
                PipelineTableRequest tReq = req.getTables().get(i);
                PipelineTable pt = PipelineTable.builder()
                        .pipeline(entity)
                        .sourceTable(tReq.getSourceTable())
                        .sourceSchemaSql(tReq.getSourceSchemaSql())
                        .executionOrder(tReq.getExecutionOrder())
                        .build();
                if (i < targetTableNames.size() && targetTableNames.get(i) != null && !targetTableNames.get(i).isBlank()) {
                    TargetTableMapping ttm = TargetTableMapping.builder()
                            .pipelineTable(pt)
                            .targetTable(targetTableNames.get(i))
                            .writeMode(entity.getDefaultWriteMode())
                            .build();
                    pt.getTargetTableMappings().add(ttm);
                }
                entity.getPipelineTables().add(pt);
            }
        }

        // Per-table write mode overrides
        if (req.getTableWriteModeOverrides() != null && !req.getTableWriteModeOverrides().isEmpty()) {
            boolean writeModeChanged = false;
            for (var override : req.getTableWriteModeOverrides()) {
                var ttmOpt = entity.getPipelineTables().stream()
                        .flatMap(pt -> pt.getTargetTableMappings().stream())
                        .filter(ttm -> ttm.getId().equals(override.getTargetTableMappingId()))
                        .findFirst();
                if (ttmOpt.isPresent()) {
                    TargetTableMapping ttm = ttmOpt.get();
                    if (override.getWriteMode() != null && override.getWriteMode() != ttm.getWriteMode()) {
                        ttm.setWriteMode(override.getWriteMode());
                        writeModeChanged = true;
                    }
                }
            }
            if (writeModeChanged) {
                entity.setStatus(PipelineStatus.NOT_VALIDATED);
                entity.setValidationErrors(null);
            }
        }

        Pipeline saved = repository.save(entity);
        workflowService.syncWorkflowStatusForPipeline(saved.getId());
        return pipelineMapper.toResponse(saved);
    }

    // =========================================================================
    // TABLE PAIR MANAGEMENT
    // =========================================================================

    @Override
    @Transactional
    @Tool(description = "Add a new sourceTable → targetTable mapping pair to an existing pipeline.")
    public PipelineResponse addTablePair(
            @ToolParam(description = "The unique ID of the pipeline") String pipelineId,
            @ToolParam(description = "Request containing sourceTable and targetTable names") AddTablePairRequest request) {
        Pipeline pipeline = pipelineMapper.findEntity(pipelineId);

        // Check for duplicate
        boolean exists = pipeline.getPipelineTables().stream()
                .anyMatch(pt -> pt.getSourceTable().equals(request.getSourceTable())
                        && pt.getTargetTableMappings().stream()
                        .anyMatch(ttm -> ttm.getTargetTable().equals(request.getTargetTable())));
        if (exists) {
            throw new DatashifterException(String.format(
                    "Table pair %s → %s already exists", request.getSourceTable(), request.getTargetTable()));
        }

        int nextOrder = pipeline.getPipelineTables().size();

        PipelineTable pt = PipelineTable.builder()
                .pipeline(pipeline)
                .sourceTable(request.getSourceTable())
                .executionOrder(nextOrder)
                .mappingType(TableMappingType.ONE_TO_ONE)
                .build();

        TargetTableMapping ttm = TargetTableMapping.builder()
                .pipelineTable(pt)
                .targetTable(request.getTargetTable())
                .writeMode(pipeline.getDefaultWriteMode())
                .build();

        pt.getTargetTableMappings().add(ttm);
        pipeline.getPipelineTables().add(pt);
        pipeline.setStatus(PipelineStatus.NOT_VALIDATED);
        pipeline.setValidationErrors(null);

        log.info("Added table pair: {} → {} to pipeline {}", request.getSourceTable(), request.getTargetTable(), pipelineId);
        Pipeline saved = repository.save(pipeline);
        workflowService.syncWorkflowStatusForPipeline(saved.getId());
        return pipelineMapper.toResponse(saved);
    }

    @Override
    @Transactional
    @Tool(description = "Remove a source→target table pair from a pipeline by pipelineId and pipelineTableId.")
    public PipelineResponse removeTablePair(
            @ToolParam(description = "The unique ID of the pipeline") String pipelineId,
            @ToolParam(description = "The unique ID of the pipelineTable entry to remove") String pipelineTableId) {
        Pipeline pipeline = pipelineMapper.findEntity(pipelineId);

        boolean removed = pipeline.getPipelineTables().removeIf(pt -> pt.getId().equals(pipelineTableId));
        if (!removed) {
            throw new ResourceNotFoundException("PipelineTable", pipelineTableId);
        }

        // Re-order remaining tables
        int order = 0;
        for (PipelineTable pt : pipeline.getPipelineTables()) {
            pt.setExecutionOrder(order++);
        }
        pipeline.setStatus(PipelineStatus.NOT_VALIDATED);
        pipeline.setValidationErrors(null);

        log.info("Removed table pair {} from pipeline {}", pipelineTableId, pipelineId);
        Pipeline saved = repository.save(pipeline);
        workflowService.syncWorkflowStatusForPipeline(saved.getId());
        return pipelineMapper.toResponse(saved);
    }

    // =========================================================================
    // GET
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    @Tool(description = "Get full details of a pipeline by ID, including source/target connection IDs, status, settings, table mappings, column mappings, transformations, filters, and validation errors.")
    public PipelineResponse getById(
            @ToolParam(description = "The unique ID of the pipeline") String id) {
        return pipelineMapper.toResponse(pipelineMapper.findEntity(id));
    }

    @Override
    @Transactional(readOnly = true)
    @Tool(description = "List all pipelines in the current organization with their summary status, source/target connection IDs, progress, validation errors, and table counts.")
    public List<PipelineSummaryResponse> getAll() {
        String orgId = UserContext.getCurrentOrgId();
        return repository.findByOrgId(orgId).stream().map(pipelineMapper::toSummaryResponse).collect(Collectors.toList());
    }

    // =========================================================================
    // DELETE
    // =========================================================================

    @Override
    @Transactional
    @Tool(description = "Delete a pipeline by ID if it is not currently running and not linked to a workflow.")
    public void delete(
            @ToolParam(description = "The unique ID of the pipeline to delete") String id) {
        Pipeline entity = pipelineMapper.findEntity(id);
        if (entity.getStatus() == PipelineStatus.RUNNING) {
            throw new DatashifterException("Cannot delete a running pipeline. Pause or stop it first.");
        }
        workflowNodeRepository.findByPipelineIdWithWorkflow(id).ifPresent(node -> {
            throw new DatashifterException("Cannot delete pipeline because it is linked to workflow '"
                    + node.getWorkflow().getName() + "'. Remove it from the workflow first.");
        });
        repository.deleteById(id);
    }

    // =========================================================================
    // ACTIONS
    // =========================================================================

    @Override
    @Transactional
    @Tool(description = "Perform an execution or lifecycle action on a pipeline (VALIDATE, START, PAUSE, RESUME, STOP) and return the updated pipeline state and any validation errors.")
    public PipelineResponse performAction(
            @ToolParam(description = "The unique ID of the pipeline") String id,
            @ToolParam(description = "The action request containing action (VALIDATE, START, PAUSE, RESUME, STOP)") PipelineActionRequest action) {
        return pipelineActionHelper.performAction(id, action);
    }


    // =========================================================================
    // UPDATE MAPPINGS
    // =========================================================================

    @Override
    @Transactional
    @Tool(description = "Update all table pairs, column mappings, transformations (e.g., TRIM, UPPER, LOWER, CONCAT, REPLACE, TYPE_CAST, COALESCE, UDF), and row filters for a pipeline.")
    public PipelineResponse updateMappings(
            @ToolParam(description = "The unique ID of the pipeline") String pipelineId,
            @ToolParam(description = "Full list of source→target table mapping definitions including columnMappings, transformations, and filters") List<PipelineTableRequest> tables) {
        Pipeline entity = pipelineMapper.findEntity(pipelineId);
        if (!LifecycleStateFactory.fromPipelineStatus(entity.getStatus()).canEdit()) {
            throw new IllegalStateException("Cannot update mappings while pipeline is in state: " + entity.getStatus());
        }
        pipelineMapper.applyMappings(entity, tables);
        Pipeline saved = repository.save(entity);
        workflowService.syncWorkflowStatusForPipeline(saved.getId());
        return pipelineMapper.toResponse(saved);
    }

    // =========================================================================
    // PRIVATE HELPERS
    // =========================================================================


    // =========================================================================
    // EXPORT & IMPORT & ROLLBACK
    // =========================================================================

    @Override
    @Transactional(readOnly = true)
    @Tool(description = "Export a validated or completed pipeline configuration as a portable JSON DTO including connections, table pairs, column mappings, transformations, and filters.")
    public PipelineExportDto exportPipeline(
            @ToolParam(description = "The unique ID of the pipeline to export") String id) {
        return pipelineImportExportHelper.exportPipeline(id);
    }

    @Override
    @Transactional
    @Tool(description = "Import and create a complete pipeline (including tables, column mappings, transformations, filters, and referenced connections) from a PipelineExportDto structure.")
    public PipelineImportResultDto importPipeline(
            @ToolParam(description = "Complete pipeline export DTO containing pipeline config and connection configs") PipelineExportDto exportDto) {
        return pipelineImportExportHelper.importPipeline(exportDto);
    }

    @Override
    @Transactional
    @Tool(description = "Rollback a previously imported pipeline and any newly created connections using the rollback request.")
    public PipelineRollbackResultDto rollbackImport(
            @ToolParam(description = "Rollback request containing pipelineId and created connection IDs to remove") PipelineRollbackRequest rollbackRequest) {
        return pipelineImportExportHelper.rollbackImport(rollbackRequest);
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private CdcCheckpointService cdcCheckpointService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.datashifter.pipeline.services.interfaces.NodeSchedulerService nodeSchedulerService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.data.redis.core.StringRedisTemplate stringRedisTemplate;

    @Override
    @Transactional
    public PipelineResponse deploy(String id, String deploymentGroupId) {
        Pipeline entity = pipelineMapper.findEntity(id);
        if (workflowNodeRepository.findByPipelineIdWithWorkflow(id).isPresent()) {
            throw new IllegalStateException("Cannot deploy pipeline directly while it is attached to a workflow.");
        }
        LifecycleState nextState = LifecycleStateFactory.fromPipelineStatus(entity.getStatus()).deploy();
        if (nodeSchedulerService != null && deploymentGroupId != null && !deploymentGroupId.isBlank()) {
            var chosen = nodeSchedulerService.selectBestNode(java.util.UUID.fromString(deploymentGroupId))
                    .orElseThrow(() -> new IllegalStateException("No eligible ONLINE worker nodes available in Deployment Group " + deploymentGroupId));
            entity.setAssignedNodeId(chosen.getId().toString());
        }
        entity.setStatus(LifecycleStateFactory.toPipelineStatus(nextState));
        entity.setDeploymentGroupId(deploymentGroupId);
        entity.setLastDeploymentGroupId(deploymentGroupId);
        return pipelineMapper.toResponse(repository.save(entity));
    }

    @Override
    @Transactional
    public PipelineResponse undeploy(String id) {
        return undeploy(id, false, false);
    }

    @Override
    @Transactional
    public PipelineResponse undeploy(String id, boolean clearCheckpoint, boolean clearDlq) {
        Pipeline entity = pipelineMapper.findEntity(id);
        LifecycleState nextState = LifecycleStateFactory.fromPipelineStatus(entity.getStatus()).undeploy();
        if (clearCheckpoint) {
            if (cdcCheckpointService != null) {
                cdcCheckpointService.clearCheckpoint(id);
            }
            if (entityManager != null) {
                entityManager.createQuery("DELETE FROM ChunkCursor c WHERE c.pipelineId = :pipelineId")
                        .setParameter("pipelineId", id)
                        .executeUpdate();
            }
            if (stringRedisTemplate != null) {
                var keys = stringRedisTemplate.keys("checkpoint:fenced:" + id + ":*");
                if (keys != null && !keys.isEmpty()) {
                    stringRedisTemplate.delete(keys);
                }
            }
        }
        if (clearDlq) {
            if (entityManager != null) {
                entityManager.createQuery("DELETE FROM DlqEvent d WHERE d.pipelineId = :pipelineId")
                        .setParameter("pipelineId", id)
                        .executeUpdate();
            }
            if (stringRedisTemplate != null) {
                stringRedisTemplate.delete("dlq:replay:active:" + id);
            }
        }
        entity.setStatus(LifecycleStateFactory.toPipelineStatus(nextState));
        entity.setDeploymentGroupId(null);
        entity.setAssignedNodeId(null);
        return pipelineMapper.toResponse(repository.save(entity));
    }

    @Override
    @Transactional
    public PipelineResponse clonePipeline(String id) {
        Pipeline entity = pipelineMapper.findEntity(id);
        Pipeline cloned = Pipeline.builder()
                .name(entity.getName() + " (Copy)")
                .description(entity.getDescription())
                .namespace(entity.getNamespace())
                .createdBy(entity.getCreatedBy())
                .sourceConnectionId(entity.getSourceConnectionId())
                .targetConnectionId(entity.getTargetConnectionId())
                .sourceAdapterId(entity.getSourceAdapterId())
                .targetAdapterId(entity.getTargetAdapterId())
                .sourceConfig(entity.getSourceConfig())
                .targetConfig(entity.getTargetConfig())
                .status(PipelineStatus.NOT_VALIDATED)
                .validationErrors(null)
                .chunkSize(entity.getChunkSize())
                .defaultWriteMode(entity.getDefaultWriteMode())
                .ignoreExceptions(entity.getIgnoreExceptions())
                .maxErrorThreshold(entity.getMaxErrorThreshold())
                .logSourceRow(entity.getLogSourceRow())
                .parallelWorkers(entity.getParallelWorkers())
                .sourcePoolSize(entity.getSourcePoolSize())
                .targetPoolSize(entity.getTargetPoolSize())
                .previewInflightRecords(entity.getPreviewInflightRecords())
                .deploymentGroupId(null)
                .lastDeploymentGroupId(null)
                .assignedNodeId(null)
                .clearLogsOnStart(entity.getClearLogsOnStart())
                .pipelineMode(entity.getPipelineMode())
                .cdcDirectoryPath(entity.getCdcDirectoryPath())
                .cdcFilePattern(entity.getCdcFilePattern())
                .cdcStartingScn(entity.getCdcStartingScn())
                .cdcLogType(entity.getCdcLogType())
                .cdcFlushIntervalMs(entity.getCdcFlushIntervalMs())
                .cdcBatchSize(entity.getCdcBatchSize())
                .build();

        if (entity.getPipelineTables() != null) {
            for (PipelineTable srcTable : entity.getPipelineTables()) {
                PipelineTable clonedTable = PipelineTable.builder()
                        .pipeline(cloned)
                        .sourceTable(srcTable.getSourceTable())
                        .executionOrder(srcTable.getExecutionOrder())
                        .mappingType(srcTable.getMappingType())
                        .sourceSchemaSql(srcTable.getSourceSchemaSql())
                        .build();

                if (srcTable.getFilters() != null) {
                    for (Filter srcFilter : srcTable.getFilters()) {
                        clonedTable.getFilters().add(Filter.builder()
                                .pipelineTable(clonedTable)
                                .columnName(srcFilter.getColumnName())
                                .operator(srcFilter.getOperator())
                                .value(srcFilter.getValue())
                                .logicalOperator(srcFilter.getLogicalOperator())
                                .filterOrder(srcFilter.getFilterOrder())
                                .build());
                    }
                }

                if (srcTable.getTargetTableMappings() != null) {
                    for (TargetTableMapping srcTarget : srcTable.getTargetTableMappings()) {
                        TargetTableMapping clonedTarget = TargetTableMapping.builder()
                                .pipelineTable(clonedTable)
                                .targetTable(srcTarget.getTargetTable())
                                .writeMode(srcTarget.getWriteMode())
                                .build();

                        if (srcTarget.getColumnMappings() != null) {
                            for (ColumnMapping srcCol : srcTarget.getColumnMappings()) {
                                ColumnMapping clonedCol = ColumnMapping.builder()
                                        .targetTableMapping(clonedTarget)
                                        .sourceColumn(srcCol.getSourceColumn())
                                        .sourceType(srcCol.getSourceType())
                                        .targetColumn(srcCol.getTargetColumn())
                                        .targetType(srcCol.getTargetType())
                                        .mappingOrder(srcCol.getMappingOrder())
                                        .defaultValue(srcCol.getDefaultValue())
                                        .build();

                                if (srcCol.getTransformations() != null) {
                                    for (Transformation srcTx : srcCol.getTransformations()) {
                                        clonedCol.getTransformations().add(Transformation.builder()
                                                .columnMapping(clonedCol)
                                                .functionName(srcTx.getFunctionName())
                                                .arguments(srcTx.getArguments())
                                                .executionOrder(srcTx.getExecutionOrder())
                                                .build());
                                    }
                                }
                                clonedTarget.getColumnMappings().add(clonedCol);
                            }
                        }
                        clonedTable.getTargetTableMappings().add(clonedTarget);
                    }
                }
                cloned.getPipelineTables().add(clonedTable);
            }
        }

        Pipeline saved = repository.save(cloned);
        return pipelineMapper.toResponse(saved);
    }
}
