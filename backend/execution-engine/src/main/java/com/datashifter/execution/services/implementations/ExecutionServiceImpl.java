package com.datashifter.execution.services.implementations;

import com.datashifter.common.enums.PipelineMode;
import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.events.KafkaTopics;
import com.datashifter.common.events.PipelineEvents.ProgressEvent;
import com.datashifter.common.exceptions.ResourceNotFoundException;
import com.datashifter.common.models.Connection;
import com.datashifter.common.models.Pipeline;
import com.datashifter.connector.factories.ConnectorFactory;
import com.datashifter.connector.spi.interfaces.ConnectionConfig;
import com.datashifter.connector.spi.interfaces.DatabaseConnector;
import com.datashifter.execution.adapters.AdapterEnforcementService;
import com.datashifter.execution.cdc.CdcStreamExecutor;
import com.datashifter.execution.contexts.ExecutionContext;
import com.datashifter.execution.repositories.ExecutionConnectionRepository;
import com.datashifter.execution.repositories.ExecutionPipelineRepository;
import com.datashifter.execution.services.DistributedLeaseService;
import com.datashifter.execution.services.WorkerHeartbeatService;
import com.datashifter.execution.services.interfaces.ExecutionService;
import com.datashifter.execution.strategies.transformers.UdfExecutionManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ExecutionServiceImpl implements ExecutionService {

    private final ExecutionPipelineRepository pipelineRepo;
    private final ExecutionConnectionRepository connectionRepo;
    private final ConnectorFactory connectorFactory;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final UdfExecutionManager udfExecutionManager;
    private final CdcStreamExecutor cdcStreamExecutor;
    private final AdapterEnforcementService adapterEnforcementService;
    private final ExecutionFailurePublisher executionFailurePublisher;
    private final ExecutionCheckpointHelper checkpointHelper;
    private final ExecutionBatchRunner batchRunner;
    private final DistributedLeaseService distributedLeaseService;
    private final WorkerHeartbeatService workerHeartbeatService;

    @Tool(description = "Execute a data migration or CDC pipeline by pipeline ID and execution log ID")
    @Override
    @Transactional
    public void execute(
            @ToolParam(description = "The ID of the pipeline to execute") String pipelineId,
            @ToolParam(description = "The ID of the execution log entry") String executionLogId) {
        log.info("=== Starting pipeline execution: {} ===", pipelineId);
        udfExecutionManager.clearCache();

        String nodeId = workerHeartbeatService.getNodeId();
        UUID pipelineUuid = UUID.fromString(pipelineId);
        DistributedLeaseService.LeaseResult lease = distributedLeaseService.acquireLease(pipelineUuid, nodeId);
        if (!lease.acquired()) {
            log.info("Skipping pipeline execution {}: lease already held by node {}", pipelineId, lease.ownerNodeId());
            return;
        }

        Pipeline pipeline = null;
        ExecutionContext ctx = null;

        try {
            // 1. Load full pipeline graph
            pipeline = pipelineRepo.findByIdWithFullGraph(pipelineId)
                    .orElseThrow(() -> new ResourceNotFoundException("Pipeline", pipelineId));

            // Enforce adapter installation & resolution
            Connection sourceConn = pipeline.getSourceConnectionId() != null
                    ? connectionRepo.findById(pipeline.getSourceConnectionId()).orElse(null) : null;
            Connection targetConn = pipeline.getTargetConnectionId() != null
                    ? connectionRepo.findById(pipeline.getTargetConnectionId()).orElse(null) : null;
            ConnectionConfig srcConfig = sourceConn != null
                    ? checkpointHelper.toConnectionConfig(sourceConn, pipeline.getSourcePoolSize(), pipeline)
                    : ConnectionConfig.builder().build();
            ConnectionConfig tgtConfig = targetConn != null
                    ? checkpointHelper.toConnectionConfig(targetConn, pipeline.getTargetPoolSize(), pipeline)
                    : ConnectionConfig.builder().build();
            adapterEnforcementService.enforceAdapters(pipeline, sourceConn, targetConn, srcConfig, tgtConfig);
            pipelineRepo.saveAndFlush(pipeline);

            // Check if CDC continuous streaming mode
            if (pipeline.getPipelineMode() == PipelineMode.CDC) {
                log.info("Pipeline {} is in CDC continuous streaming mode. Delegating to CdcStreamExecutor.", pipelineId);
                cdcStreamExecutor.executeCdcStream(pipeline, executionLogId);
                return;
            }

            // 2. Build execution context (validates mappings, connects to DBs)
            ctx = checkpointHelper.buildContext(pipeline, executionLogId);
            ctx.setLeaseEpoch(lease.epoch());

            // 2b. Capture snapshot position (SCN for Oracle, LSN for Postgres) at migration start for downstream CDC hand-off
            captureSnapshotPosition(pipeline, ctx, pipelineId);

            // 3. Persist and publish RUNNING status
            pipeline.setStatus(PipelineStatus.RUNNING);
            pipelineRepo.saveAndFlush(pipeline);
            checkpointHelper.publishStatus(ctx, PipelineStatus.VALIDATED, PipelineStatus.RUNNING, "Execution started");

            // 4. Table loop — sequential, user-defined order
            batchRunner.executeTableLoop(ctx);

            // 5. If we reached here without pause/stop — completed
            log.info("=== Pipeline completed: {} | Rows: {} | Errors: {} ===",
                    pipelineId, ctx.getTotalRowsProcessed().get(), ctx.getTotalErrors().get());
            pipeline.setStatus(PipelineStatus.COMPLETED);
            pipelineRepo.saveAndFlush(pipeline);

            long avgRate = ctx.computeAvgRowsPerSec();
            long totalElapsedMs = Instant.now().toEpochMilli() - ctx.getStartedAt().toEpochMilli();
            long activeElapsedMs = totalElapsedMs - ctx.getPausedDurationMs().get();
            long activeElapsedSecs = Math.max(1, activeElapsedMs / 1000);
            String completedIn = "Completed in " + checkpointHelper.formatEta(activeElapsedSecs);

            kafkaTemplate.send(KafkaTopics.PIPELINE_PROGRESS, ProgressEvent.builder()
                    .pipelineId(ctx.getPipelineId())
                    .executionLogId(ctx.getExecutionLogId())
                    .totalRowsProcessed(ctx.getTotalRowsProcessed().get())
                    .overallProgress(100.0)
                    .rowsPerSec(avgRate)
                    .avgRowsPerSec(avgRate)
                    .eta(completedIn)
                    .timestamp(Instant.now())
                    .build());

            checkpointHelper.publishStatus(ctx, PipelineStatus.RUNNING, PipelineStatus.COMPLETED, "All tables migrated");

        } catch (PipelinePausedException e) {
            log.info("Pipeline paused: {} at table {} chunk {}", pipelineId,
                    ctx != null ? ctx.getCurrentTableName() : "?", ctx != null ? ctx.getCurrentChunkNumber() : 0);
            if (pipeline != null) { pipeline.setStatus(PipelineStatus.PAUSED); pipelineRepo.saveAndFlush(pipeline); }
            if (ctx != null) checkpointHelper.publishStatus(ctx, PipelineStatus.RUNNING, PipelineStatus.PAUSED, e.getMessage());

        } catch (PipelineStoppedException e) {
            log.info("Pipeline stopped by user: {}", pipelineId);
            if (pipeline != null) { pipeline.setStatus(PipelineStatus.ERRORED); pipelineRepo.saveAndFlush(pipeline); }
            if (ctx != null) checkpointHelper.publishStatus(ctx, PipelineStatus.RUNNING, PipelineStatus.ERRORED, "Stopped by user");

        } catch (Throwable e) {
            executionFailurePublisher.handleExecutionFailure(pipelineId, executionLogId, pipeline, ctx, e instanceof Exception ex ? ex : new RuntimeException(e));
        } finally {
            distributedLeaseService.releaseLease(pipelineUuid, nodeId, lease.epoch());
        }
    }

    private void captureSnapshotPosition(Pipeline pipeline, ExecutionContext ctx, String pipelineId) {
        if (ctx.getSourceConfig() != null && ctx.getSourceConfig().getDbType() != null) {
            try {
                DatabaseConnector srcConnector = connectorFactory.getConnector(ctx.getSourceConfig().getDbType());
                Optional<String> snapshotPos = srcConnector.getCurrentSnapshotPosition(ctx.getSourceConfig());
                if (snapshotPos.isPresent()) {
                    String pos = snapshotPos.get();
                    ctx.setSnapshotPosition(pos);
                    try {
                        ctx.setSnapshotScn(Long.parseLong(pos));
                    } catch (NumberFormatException ignored) {}
                    if (pipeline.getCdcStartingScn() == null || pipeline.getCdcStartingScn().isBlank()) {
                        pipeline.setCdcStartingScn(pos);
                        pipelineRepo.saveAndFlush(pipeline);
                    }
                    log.info("Captured source database snapshot position '{}' for pipeline '{}' at migration start", pos, pipelineId);
                }
            } catch (Throwable e) {
                log.warn("Could not capture initial snapshot position for pipeline {}: {}", pipelineId, e.getMessage());
            }
        }
    }

    static class PipelinePausedException extends RuntimeException {
        PipelinePausedException(String msg) { super(msg); }
    }

    static class PipelineStoppedException extends RuntimeException {
        PipelineStoppedException(String msg) { super(msg); }
    }
}
