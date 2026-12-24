package com.datashifter.pipeline.services.implementations;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.datashifter.common.dtos.PipelineDtos.PipelineAction;
import com.datashifter.common.dtos.PipelineDtos.PipelineActionRequest;
import com.datashifter.common.dtos.PipelineDtos.PipelineResponse;
import com.datashifter.common.enums.ErrorType;
import com.datashifter.common.enums.Permissions;
import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.events.KafkaTopics;
import com.datashifter.common.events.PipelineEvents.PipelineCommandEvent;
import com.datashifter.common.events.PipelineEvents.PipelineJobEvent;
import com.datashifter.common.events.PipelineEvents.StatusChangeEvent;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.models.ErrorLog;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.repositories.CommonErrorLogRepository;
import com.datashifter.common.repositories.CommonWorkflowNodeRepository;
import com.datashifter.common.security.UserContext;
import com.datashifter.common.services.SubscriptionLimitChecker;
import com.datashifter.pipeline.models.DeploymentGroup;
import com.datashifter.pipeline.models.WorkerNodeStatus;
import com.datashifter.pipeline.repositories.DeploymentGroupRepository;
import com.datashifter.pipeline.repositories.PipelineRepository;
import com.datashifter.pipeline.repositories.WorkerNodeRepository;
import com.datashifter.pipeline.services.interfaces.NodeSchedulerService;
import com.datashifter.pipeline.services.interfaces.WorkflowService;
import com.datashifter.pipeline.statemachine.PipelineStateMachine;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class PipelineActionHelper {

    private final PipelineMapper pipelineMapper;
    private final PipelineRepository repository;
    private final EntityManager entityManager;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final StringRedisTemplate redisTemplate;
    private final SubscriptionLimitChecker limitChecker;
    private final MappingService mappingService;
    private final ObjectMapper objectMapper;
    private final CommonWorkflowNodeRepository workflowNodeRepository;
    private final WorkflowService workflowService;
    private final EngineLivenessService engineLivenessService;
    private final PipelineAdapterValidator pipelineAdapterValidator;
    private final DeploymentGroupRepository deploymentGroupRepository;
    private final WorkerNodeRepository workerNodeRepository;
    private final CommonErrorLogRepository errorLogRepository;

    @Autowired(required = false)
    private NodeSchedulerService nodeSchedulerService;

    public PipelineResponse performAction(String id, PipelineActionRequest action) {
        Pipeline entity = pipelineMapper.findEntity(id);

        switch (action.getAction()) {
            case VALIDATE:
                handleValidate(entity);
                break;

            case START:
            case RESUME:
                handleStartOrResume(id, entity, action.getAction());
                break;

            case PAUSE:
                handlePause(id, entity);
                break;

            case STOP:
                handleStop(id, entity);
                break;
        }

        Pipeline saved = repository.save(entity);
        workflowService.syncWorkflowStatusForPipeline(saved.getId());
        return pipelineMapper.toResponse(saved);
    }

    private void handleValidate(Pipeline entity) {
        UserContext.assertPermission(Permissions.PIPELINE_EDIT);
        List<String> valErrors = mappingService.validatePipeline(entity);
        if (valErrors.isEmpty()) {
            PipelineStateMachine.validateTransition(entity.getStatus(), PipelineStatus.VALIDATED);
            entity.setStatus(PipelineStatus.VALIDATED);
            entity.setValidationErrors(null);
        } else {
            PipelineStateMachine.validateTransition(entity.getStatus(), PipelineStatus.INVALID);
            entity.setStatus(PipelineStatus.INVALID);
            try {
                entity.setValidationErrors(objectMapper.writeValueAsString(valErrors));
            } catch (Exception ex) {
                entity.setValidationErrors(String.join("\n", valErrors));
            }
        }
    }

    private void handleStartOrResume(String id, Pipeline entity, PipelineAction action) {
        UserContext.assertPermission(Permissions.PIPELINE_RUN);
        workflowNodeRepository.findByPipelineIdWithWorkflow(id).ifPresent(node -> {
            throw new DatashifterException("Pipeline is locked to workflow '"
                    + node.getWorkflow().getName() + "' and cannot be executed independently. Run the workflow instead.");
        });
        Set<PipelineStatus> validStatusesToStartOrResume = Set.of(PipelineStatus.VALIDATED, PipelineStatus.DEPLOYED, PipelineStatus.PAUSED, PipelineStatus.ERRORED);
        if (!validStatusesToStartOrResume.contains(entity.getStatus())) {
            throw new DatashifterException("Pipeline must be deployed before it can be started.");
        }
        if (action == PipelineAction.START
                && entity.getStatus() != PipelineStatus.VALIDATED
                && entity.getStatus() != PipelineStatus.DEPLOYED) {
            List<String> valErrors = mappingService.validatePipeline(entity);
            if (!valErrors.isEmpty()) {
                throw new DatashifterException("Pipeline must be validated before it can be started: " + String.join("; ", valErrors));
            }
        }

        // Enforce parallel pipeline limit
        String orgId = UserContext.getCurrentOrgId();
        long runningCount = repository.findByOrgId(orgId).stream()
                .filter(p -> p.getStatus() == PipelineStatus.RUNNING).count();
        limitChecker.assertCanRunParallel(orgId, runningCount);

        // Verify execution engine is running before starting or clearing state
        if (!engineLivenessService.isEngineAlive()) {
            engineLivenessService.handleEngineOffline(id, true);
            throw new DatashifterException(EngineLivenessService.OFFLINE_MSG);
        }

        // Verify at least one ONLINE worker node exists in the target Deployment Group
        validateDeploymentGroupOnlineNodes(entity);

        // Verify required adapters are installed before starting
        pipelineAdapterValidator.validateAdapters(entity);

        // When starting or re-running from scratch (START), remove existing chunk_cursors, error_logs, and checkpoints
        boolean shouldClearLogs = entity.getClearLogsOnStart() == null || entity.getClearLogsOnStart();

        if (action == PipelineAction.START) {
            int deletedCursors = entityManager.createQuery("DELETE FROM ChunkCursor c WHERE c.pipelineId = :pipelineId")
                    .setParameter("pipelineId", id)
                    .executeUpdate();
            if (shouldClearLogs) {
                entityManager.createQuery("DELETE FROM ErrorLog e WHERE e.pipelineId = :pipelineId")
                        .setParameter("pipelineId", id)
                        .executeUpdate();
            }
            var checkpointKeys = redisTemplate.keys("pipeline:" + id + ":table:*:checkpoint");
            if (checkpointKeys != null && !checkpointKeys.isEmpty()) {
                redisTemplate.delete(checkpointKeys);
            }
            if (shouldClearLogs) {
                redisTemplate.delete("pipeline:" + id + ":stats");
            }
            log.info("Cleared {} chunk_cursors, error_logs (cleared={}), and Redis checkpoints for pipeline {} on START",
                    deletedCursors, shouldClearLogs, id);
        } else {
            if (shouldClearLogs) {
                entityManager.createQuery("DELETE FROM ErrorLog e WHERE e.pipelineId = :pipelineId")
                        .setParameter("pipelineId", id)
                        .executeUpdate();
                if (redisTemplate.opsForHash() != null) {
                    redisTemplate.opsForHash().put("pipeline:" + id + ":stats", "errorsSkipped", "0");
                }
            }
        }

        PipelineStatus target = PipelineStatus.RUNNING;
        PipelineStateMachine.validateTransition(entity.getStatus(), target);
        entity.setStatus(target);
        repository.save(entity);
        kafkaTemplate.send(KafkaTopics.PIPELINE_JOBS,
                PipelineJobEvent.builder()
                        .pipelineId(id)
                        .action(action.name())
                        .timestamp(Instant.now())
                        .build());
    }

    private void handlePause(String id, Pipeline entity) {
        UserContext.assertPermission(Permissions.PIPELINE_PAUSE);
        workflowNodeRepository.findByPipelineIdWithWorkflow(id).ifPresent(node -> {
            throw new DatashifterException("Pipeline is locked to workflow '"
                    + node.getWorkflow().getName() + "' and cannot be controlled independently. Pause the workflow instead.");
        });
        PipelineStateMachine.validateTransition(entity.getStatus(), PipelineStatus.PAUSED);
        entity.setStatus(PipelineStatus.PAUSED);  // Update DB immediately
        repository.save(entity);
        kafkaTemplate.send(KafkaTopics.PIPELINE_COMMANDS,
                PipelineCommandEvent.builder()
                        .pipelineId(id).command("PAUSE").timestamp(Instant.now()).build());
    }

    private void handleStop(String id, Pipeline entity) {
        UserContext.assertPermission(Permissions.PIPELINE_STOP);
        workflowNodeRepository.findByPipelineIdWithWorkflow(id).ifPresent(node -> {
            throw new DatashifterException("Pipeline is locked to workflow '"
                    + node.getWorkflow().getName() + "' and cannot be controlled independently. Stop the workflow instead.");
        });
        entity.setStatus(PipelineStatus.ERRORED);  // Update DB immediately
        repository.save(entity);
        kafkaTemplate.send(KafkaTopics.PIPELINE_COMMANDS,
                PipelineCommandEvent.builder()
                        .pipelineId(id).command("STOP").timestamp(Instant.now()).build());
    }

    private void validateDeploymentGroupOnlineNodes(Pipeline entity) {
        String groupIdStr = entity.getDeploymentGroupId();
        if (groupIdStr == null || groupIdStr.isBlank()) {
            return;
        }

        UUID groupId;
        try {
            groupId = UUID.fromString(groupIdStr);
        } catch (IllegalArgumentException ex) {
            failPipelineForOfflineGroup(entity, "Invalid Deployment Group ID: " + groupIdStr);
            return;
        }

        DeploymentGroup group = deploymentGroupRepository.findById(groupId).orElse(null);
        if (group == null) {
            failPipelineForOfflineGroup(entity, "Deployment Group not found: " + groupIdStr);
            return;
        }

        boolean hasOnlineNode;
        if (nodeSchedulerService != null) {
            hasOnlineNode = nodeSchedulerService.selectBestNode(groupId).isPresent();
        } else if (group.isDefault() && (group.getNodes() == null || group.getNodes().isEmpty())) {
            hasOnlineNode = workerNodeRepository.findAll().stream()
                    .anyMatch(node -> node.getStatus() == WorkerNodeStatus.ONLINE);
        } else {
            hasOnlineNode = group.getNodes() != null && group.getNodes().stream()
                    .anyMatch(node -> node.getStatus() == WorkerNodeStatus.ONLINE);
        }
        if (!hasOnlineNode) {
            failPipelineForOfflineGroup(entity,
                    "No ONLINE worker nodes available in Deployment Group " + group.getName());
        }
    }

    private void failPipelineForOfflineGroup(Pipeline entity, String errorMessage) {
        PipelineStatus prev = entity.getStatus();
        entity.setStatus(PipelineStatus.FAILED);
        repository.save(entity);

        ErrorLog errorLog = ErrorLog.builder()
                .pipelineId(entity.getId())
                .errorType(ErrorType.CONNECTION_LOST)
                .sourceTable("SYSTEM")
                .targetTable("DEPLOYMENT_GROUP")
                .errorMessage(errorMessage)
                .chunkNumber(0L)
                .rowNumber(0L)
                .build();
        errorLogRepository.save(errorLog);

        kafkaTemplate.send(KafkaTopics.PIPELINE_STATUS, StatusChangeEvent.builder()
                .pipelineId(entity.getId())
                .previousStatus(prev)
                .newStatus(PipelineStatus.FAILED)
                .reason(errorMessage)
                .timestamp(Instant.now())
                .build());

        workflowService.syncWorkflowStatusForPipeline(entity.getId());
        log.error("Pipeline {} transitioned to FAILED: {}", entity.getId(), errorMessage);
        throw new DatashifterException(errorMessage);
    }
}
