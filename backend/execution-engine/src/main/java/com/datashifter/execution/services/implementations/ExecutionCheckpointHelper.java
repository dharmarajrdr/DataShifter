package com.datashifter.execution.services.implementations;

import java.time.Instant;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.events.KafkaTopics;
import com.datashifter.common.events.PipelineEvents.ProgressEvent;
import com.datashifter.common.events.PipelineEvents.StatusChangeEvent;
import com.datashifter.common.models.Connection;
import com.datashifter.common.models.Filter;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.models.PipelineTable;
import com.datashifter.common.models.TargetTableMapping;
import com.datashifter.common.utils.EncryptionUtil;
import com.datashifter.connector.factories.ConnectorFactory;
import com.datashifter.connector.spi.interfaces.ConnectionConfig;
import com.datashifter.connector.spi.interfaces.DatabaseConnector;
import com.datashifter.execution.checkpoint.CheckpointManager;
import com.datashifter.execution.checkpoint.CheckpointManager.Checkpoint;
import com.datashifter.execution.contexts.ExecutionContext;
import com.datashifter.execution.contexts.ExecutionContext.TargetTableContext;
import com.datashifter.execution.repositories.ExecutionConnectionRepository;
import com.datashifter.execution.strategies.filters.FilterChain;
import com.datashifter.execution.strategies.filters.RowFilter;
import com.datashifter.execution.strategies.writers.WriteStrategyExecutor;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Helper component for building execution context, managing checkpoints,
 * estimating row counts, and publishing progress/status events.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ExecutionCheckpointHelper {

    private final ExecutionConnectionRepository connectionRepo;
    private final ConnectorFactory connectorFactory;
    private final CheckpointManager checkpointManager;
    private final WriteStrategyExecutor writeStrategyExecutor;
    private final ColumnMappingResolver columnMappingResolver;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public ExecutionContext buildContext(Pipeline pipeline, String executionLogId) {
        Connection sourceConn = pipeline.getSourceConnectionId() != null
                ? connectionRepo.findById(pipeline.getSourceConnectionId()).orElse(null)
                : null;
        Connection targetConn = pipeline.getTargetConnectionId() != null
                ? connectionRepo.findById(pipeline.getTargetConnectionId()).orElse(null)
                : null;

        ConnectionConfig srcConfig = sourceConn != null
                ? toConnectionConfig(sourceConn, pipeline.getSourcePoolSize(), pipeline)
                : ConnectionConfig.builder().build();
        ConnectionConfig tgtConfig = targetConn != null
                ? toConnectionConfig(targetConn, pipeline.getTargetPoolSize(), pipeline)
                : ConnectionConfig.builder().build();

        ExecutionContext ctx = ExecutionContext.builder()
                .pipelineId(pipeline.getId())
                .executionLogId(executionLogId)
                .pipeline(pipeline)
                .sourceConfig(srcConfig)
                .targetConfig(tgtConfig)
                .startedAt(Instant.now())
                .build();

        int srcPool = pipeline.getSourcePoolSize() != null ? pipeline.getSourcePoolSize() : 1;
        int tgtPool = pipeline.getTargetPoolSize() != null ? pipeline.getTargetPoolSize() : 1;
        log.info("Connection pools: Source DB = {} connections, Target DB = {} connections", srcPool, tgtPool);

        DatabaseConnector sourceConnector = (ctx.getSourceConfig() != null && ctx.getSourceConfig().getDbType() != null)
                ? connectorFactory.getConnector(ctx.getSourceConfig().getDbType())
                : null;
        DatabaseConnector targetConnector = (ctx.getTargetConfig() != null && ctx.getTargetConfig().getDbType() != null)
                ? connectorFactory.getConnector(ctx.getTargetConfig().getDbType())
                : null;

        for (PipelineTable pt : pipeline.getPipelineTables()) {
            List<RowFilter> filters = pt.getFilters().stream()
                    .sorted(Comparator.comparing(Filter::getFilterOrder))
                    .map(f -> FilterChain.createFilter(f.getColumnName(), f.getOperator(), f.getValue()))
                    .collect(Collectors.toList());
            ctx.getFilterChains().put(pt.getId(), new FilterChain(filters));

            for (TargetTableMapping ttm : pt.getTargetTableMappings()) {
                if (sourceConnector != null && targetConnector != null) {
                    TargetTableContext ttc = columnMappingResolver.resolve(
                            ttm, sourceConnector, targetConnector,
                            ctx.getSourceConfig(), ctx.getTargetConfig(), pt.getSourceTable());
                    columnMappingResolver.validate(ttc);
                    writeStrategyExecutor.validateStrategy(ttc);
                    ctx.getTargetTableContexts().put(ttm.getId(), ttc);
                } else {
                    TargetTableContext ttc = TargetTableContext.builder()
                            .targetTable(ttm.getTargetTable())
                            .writeMode(ttm.getWriteMode() != null ? ttm.getWriteMode().name() : "INSERT_ONLY")
                            .columnMappings(Collections.emptyList())
                            .build();
                    ctx.getTargetTableContexts().put(ttm.getId(), ttc);
                }
            }
        }

        log.info("Context built: {} tables, {} target mappings, {} filter chains",
                pipeline.getPipelineTables().size(),
                ctx.getTargetTableContexts().size(),
                ctx.getFilterChains().size());
        return ctx;
    }

    public void saveCurrentCheckpoint(ExecutionContext ctx, String tableName,
                                      long chunkNumber, String lastPkValue) {
        checkpointManager.forceCheckpoint(Checkpoint.builder()
                .pipelineId(ctx.getPipelineId())
                .tableName(tableName)
                .currentTableIndex(ctx.getCurrentTableIndex())
                .lastCommittedChunk(chunkNumber)
                .lastCommittedPk(lastPkValue)
                .rowsProcessed(ctx.getTotalRowsProcessed().get())
                .timestamp(Instant.now())
                .build());
    }

    public void publishProgress(ExecutionContext ctx, PipelineTable pt, long chunkNumber, long rowsInChunk,
                                long totalRowsInTable, long totalRowsAllTables, List<Map<String, Object>> targetRecords) {
        boolean previewEnabled = ctx.getPipeline().getPreviewInflightRecords() != null
                && ctx.getPipeline().getPreviewInflightRecords();
        List<Map<String, Object>> inflight = List.of();
        if (previewEnabled && targetRecords != null && !targetRecords.isEmpty()) {
            inflight = targetRecords.subList(Math.max(0, targetRecords.size() - 25), targetRecords.size());
        }

        long rowsProcessed = ctx.getTotalRowsProcessed().get();
        long rowsPerSec = ctx.computeRowsPerSec();
        long avgRowsPerSec = ctx.computeAvgRowsPerSec();

        String eta = "—";
        if (avgRowsPerSec > 0 && totalRowsAllTables > rowsProcessed) {
            long remainingRows = totalRowsAllTables - rowsProcessed;
            long remainingSecs = remainingRows / avgRowsPerSec;
            eta = formatEta(remainingSecs);
        }

        ProgressEvent event = ProgressEvent.builder()
                .pipelineId(ctx.getPipelineId())
                .executionLogId(ctx.getExecutionLogId())
                .tableName(pt.getSourceTable())
                .tableIndex(ctx.getCurrentTableIndex())
                .totalTables(ctx.getPipeline().getPipelineTables().size())
                .chunkNumber(chunkNumber)
                .rowsProcessedInChunk(rowsInChunk)
                .totalRowsProcessed(rowsProcessed)
                .totalRowsInTable(totalRowsInTable)
                .overallProgress(ctx.computeOverallProgress(totalRowsAllTables))
                .rowsPerSec(rowsPerSec)
                .avgRowsPerSec(avgRowsPerSec)
                .eta(eta)
                .timestamp(Instant.now())
                .inflightRecords(inflight)
                .build();
        kafkaTemplate.send(KafkaTopics.PIPELINE_PROGRESS, event);
    }

    public String formatEta(long totalSeconds) {
        if (totalSeconds < 60) return totalSeconds + "sec";
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long secs = totalSeconds % 60;
        if (hours > 0) return String.format("%dhr %dmin %dsec", hours, minutes, secs);
        return String.format("%dmin %dsec", minutes, secs);
    }

    public void publishStatus(ExecutionContext ctx, PipelineStatus from,
                              PipelineStatus to, String reason) {
        kafkaTemplate.send(KafkaTopics.PIPELINE_STATUS, StatusChangeEvent.builder()
                .pipelineId(ctx.getPipelineId())
                .executionLogId(ctx.getExecutionLogId())
                .previousStatus(from)
                .newStatus(to)
                .reason(reason)
                .timestamp(Instant.now())
                .build());
    }

    public long estimateTotalRows(ExecutionContext ctx, List<PipelineTable> tables) {
        if (ctx.getSourceConfig() == null || ctx.getSourceConfig().getDbType() == null) {
            return 0;
        }
        try {
            DatabaseConnector sourceConnector = connectorFactory.getConnector(ctx.getSourceConfig().getDbType());
            long total = 0;
            for (PipelineTable pt : tables) {
                total += sourceConnector.getEstimatedRowCount(ctx.getSourceConfig(), pt.getSourceTable());
            }
            return total;
        } catch (Exception e) {
            log.debug("Could not estimate total rows: {}", e.getMessage());
            return 0;
        }
    }

    public ConnectionConfig toConnectionConfig(Connection conn, Integer poolSize, Pipeline pipeline) {
        String pwd = null;
        if (conn.getEncryptedPassword() != null && !conn.getEncryptedPassword().isBlank()) {
            try {
                pwd = EncryptionUtil.decrypt(conn.getEncryptedPassword());
            } catch (Exception ignored) {
                pwd = conn.getEncryptedPassword();
            }
        }
        return ConnectionConfig.builder()
                .connectionId(conn.getId())
                .dbType(conn.getDbType())
                .host(conn.getHost())
                .port(conn.getPort())
                .databaseName(conn.getDatabaseName())
                .schemaName(conn.getSchemaName())
                .username(conn.getUsername())
                .password(pwd)
                .maxPoolSize(poolSize != null ? poolSize : 10)
                .ignoreExceptions(pipeline != null && Boolean.TRUE.equals(pipeline.getIgnoreExceptions()))
                .maxErrorThreshold(pipeline != null && pipeline.getMaxErrorThreshold() != null ? pipeline.getMaxErrorThreshold() : 1000)
                .build();
    }
}
