package com.datashifter.execution.services.implementations;

import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.models.PipelineTable;
import com.datashifter.common.models.TargetTableMapping;
import com.datashifter.connector.factories.ConnectorFactory;
import com.datashifter.connector.spi.interfaces.DatabaseConnector;
import com.datashifter.connector.spi.interfaces.WriteResult;
import com.datashifter.execution.adapters.AdapterExecutionBridge;
import com.datashifter.execution.adapters.AdapterExecutionManager;
import com.datashifter.execution.checkpoint.CheckpointManager;
import com.datashifter.execution.checkpoint.CheckpointManager.Checkpoint;
import com.datashifter.execution.checkpoint.FencedCheckpointService;
import com.datashifter.execution.consumers.CommandRegistry;
import com.datashifter.execution.contexts.ExecutionContext;
import com.datashifter.execution.contexts.ExecutionContext.TargetTableContext;
import com.datashifter.execution.contexts.TransformationExecutionContext;
import com.datashifter.execution.contexts.TransformationExecutionContextHolder;
import com.datashifter.execution.parallel.ChunkSizeTuner;
import com.datashifter.execution.parallel.ParallelChunkProcessor;
import com.datashifter.execution.parallel.ParallelConfig;
import com.datashifter.execution.services.implementations.ExecutionServiceImpl.PipelinePausedException;
import com.datashifter.execution.services.implementations.ExecutionServiceImpl.PipelineStoppedException;
import com.datashifter.execution.strategies.filters.FilterChain;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Executes the table-by-table and chunk-by-chunk batch migration loop,
 * including read-ahead, filtering, column mapping, target writing, and error handling.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ExecutionBatchRunner {

    private final ConnectorFactory connectorFactory;
    private final CheckpointManager checkpointManager;
    private final ColumnMapperService columnMapperService;
    private final CommandRegistry commandRegistry;
    private final ChunkSizeTuner chunkSizeTuner;
    private final ParallelChunkProcessor parallelChunkProcessor;
    private final ParallelConfig parallelConfig;
    private final AdapterExecutionManager adapterExecutionManager;
    private final AdapterExecutionBridge adapterExecutionBridge;
    private final ExecutionCheckpointHelper checkpointHelper;
    private final ExecutionErrorHandler errorHandler;
    private final FencedCheckpointService fencedCheckpointService;

    public void executeTableLoop(ExecutionContext ctx) {
        long previousRows = checkpointManager.getTotalRowsFromCheckpoints(ctx.getPipelineId());
        if (previousRows > 0) {
            ctx.getTotalRowsProcessed().set(previousRows);
            ctx.markResumed();
            log.info("Resumed with {} previously processed rows", previousRows);
        }

        List<PipelineTable> tables = ctx.getPipeline().getPipelineTables().stream().toList();
        long totalRowsAllTables = checkpointHelper.estimateTotalRows(ctx, tables);

        for (int i = 0; i < tables.size(); i++) {
            PipelineTable pt = tables.get(i);
            ctx.setCurrentTableIndex(i);
            ctx.setCurrentTableName(pt.getSourceTable());

            UUID pipelineUuid = UUID.fromString(ctx.getPipelineId());
            Optional<Long> fencedOffset = fencedCheckpointService.loadCheckpoint(pipelineUuid, pt.getSourceTable());
            Checkpoint cp = checkpointManager.loadCheckpoint(ctx.getPipelineId(), pt.getSourceTable());
            if (fencedOffset.isPresent()) {
                log.info("Loaded fenced checkpoint for pipeline {} table {}: offset={}",
                        ctx.getPipelineId(), pt.getSourceTable(), fencedOffset.get());
                if (cp == null) {
                    cp = Checkpoint.builder()
                            .pipelineId(ctx.getPipelineId())
                            .tableName(pt.getSourceTable())
                            .currentTableIndex(i)
                            .lastCommittedChunk(fencedOffset.get().intValue())
                            .build();
                }
            }
            if (cp != null && cp.getLastCommittedChunk() == -1) {
                log.info("Table {} already completed, skipping", pt.getSourceTable());
                continue;
            }

            log.info("--- Processing table {}/{}: {} ---", i + 1, tables.size(), pt.getSourceTable());
            executeChunkLoop(ctx, pt, cp, totalRowsAllTables);

            fencedCheckpointService.saveCheckpoint(
                    pipelineUuid,
                    pt.getSourceTable(),
                    -1L,
                    ctx.getLeaseEpoch());
            checkpointManager.forceCheckpoint(Checkpoint.builder()
                    .pipelineId(ctx.getPipelineId())
                    .tableName(pt.getSourceTable())
                    .currentTableIndex(i)
                    .lastCommittedChunk(-1)
                    .rowsProcessed(ctx.getTotalRowsProcessed().get())
                    .timestamp(Instant.now())
                    .build());
        }
    }

    private void executeChunkLoop(ExecutionContext ctx, PipelineTable pt,
                                  Checkpoint resumeCheckpoint, long totalRowsAllTables) {
        DatabaseConnector sourceConnector = (ctx.getSourceConfig() != null && ctx.getSourceConfig().getDbType() != null)
                ? connectorFactory.getConnector(ctx.getSourceConfig().getDbType())
                : null;
        DatabaseConnector targetConnector = (ctx.getTargetConfig() != null && ctx.getTargetConfig().getDbType() != null)
                ? connectorFactory.getConnector(ctx.getTargetConfig().getDbType())
                : null;

        int workerCount = parallelConfig.resolveWorkerCount(ctx.getPipeline().getParallelWorkers());
        if (workerCount > 1 && sourceConnector != null && targetConnector != null) {
            parallelChunkProcessor.process(ctx, pt, sourceConnector, targetConnector, resumeCheckpoint, totalRowsAllTables, workerCount);
            return;
        }

        String pkColumn = sourceConnector != null ? sourceConnector.getPrimaryKeyColumn(ctx.getSourceConfig(), pt.getSourceTable()) : "id";
        int baseChunkSize = ctx.getPipeline().getChunkSize() != null ? ctx.getPipeline().getChunkSize() : 1000;
        int chunkSize = baseChunkSize;
        if (sourceConnector != null) {
            ChunkSizeTuner.TuningResult tuning = chunkSizeTuner.tune(sourceConnector, ctx.getSourceConfig(), pt.getSourceTable(), baseChunkSize);
            chunkSize = tuning.getRecommendedChunkSize();
        }

        String lastPkValue = (resumeCheckpoint != null) ? resumeCheckpoint.getLastCommittedPk() : null;
        long chunkNumber = (resumeCheckpoint != null) ? resumeCheckpoint.getLastCommittedChunk() + 1 : 0;
        FilterChain filterChain = ctx.getFilterChains().getOrDefault(pt.getId(), new FilterChain(List.of()));
        long totalRowsInTable = sourceConnector != null ? sourceConnector.getEstimatedRowCount(ctx.getSourceConfig(), pt.getSourceTable()) : 0;

        CompletableFuture<List<Map<String, Object>>> readAheadFuture = null;

        while (true) {
            if (commandRegistry.isPauseRequested(ctx.getPipelineId())) {
                checkpointHelper.saveCurrentCheckpoint(ctx, pt.getSourceTable(), chunkNumber - 1, lastPkValue);
                commandRegistry.clearCommand(ctx.getPipelineId());
                ctx.markPaused();
                throw new PipelinePausedException("Paused after chunk " + (chunkNumber - 1));
            }
            if (commandRegistry.isStopRequested(ctx.getPipelineId())) {
                checkpointHelper.saveCurrentCheckpoint(ctx, pt.getSourceTable(), chunkNumber - 1, lastPkValue);
                commandRegistry.clearCommand(ctx.getPipelineId());
                throw new PipelineStoppedException("Stopped by user");
            }

            ctx.setCurrentChunkNumber(chunkNumber);
            long t0 = System.currentTimeMillis();

            List<Map<String, Object>> sourceRecords = readChunk(ctx, pt, pkColumn, lastPkValue, chunkSize, readAheadFuture);
            readAheadFuture = null;

            long t1 = System.currentTimeMillis();
            if (sourceRecords.isEmpty()) {
                log.info("Table {} — no more records. Total chunks: {}", pt.getSourceTable(), chunkNumber);
                break;
            }

            String currentLastPk = extractLastPk(sourceRecords, pkColumn);
            readAheadFuture = startReadAhead(ctx, pt, pkColumn, currentLastPk, chunkSize);

            List<Map<String, Object>> filteredRecords = filterChain.apply(sourceRecords);
            long t2 = System.currentTimeMillis();

            if (filteredRecords.isEmpty()) {
                lastPkValue = currentLastPk;
                chunkNumber++;
                continue;
            }

            long rowsInChunk = filteredRecords.size();
            List<Map<String, Object>> lastTargetRecords = List.of();
            boolean succeeded = false;
            try {
                lastTargetRecords = mapAndWriteTargets(ctx, pt, filteredRecords, chunkNumber);
                succeeded = true;
            } finally {
                ctx.incrementRowsProcessed(rowsInChunk);
                if (!succeeded) {
                    try {
                        checkpointHelper.publishProgress(ctx, pt, chunkNumber, rowsInChunk, totalRowsInTable, totalRowsAllTables, lastTargetRecords);
                    } catch (Exception e) {
                        log.warn("Failed to publish final progress on chunk {} failure: {}", chunkNumber, e.getMessage());
                    }
                }
            }
            long t3 = System.currentTimeMillis();

            lastPkValue = currentLastPk;

            checkpointHelper.saveCurrentCheckpoint(ctx, pt.getSourceTable(), chunkNumber, lastPkValue);
            long t4 = System.currentTimeMillis();

            checkpointHelper.publishProgress(ctx, pt, chunkNumber, rowsInChunk, totalRowsInTable, totalRowsAllTables, lastTargetRecords);
            long t5 = System.currentTimeMillis();

            if (chunkNumber < 10) {
                log.info("PERF chunk={} rows={}: read={}ms filter={}ms transform+write={}ms checkpoint={}ms publish={}ms TOTAL={}ms",
                        chunkNumber, rowsInChunk, t1 - t0, t2 - t1, t3 - t2, t4 - t3, t5 - t4, t5 - t0);
            }

            chunkNumber++;
        }
    }

    private List<Map<String, Object>> readChunk(ExecutionContext ctx, PipelineTable pt, String pkColumn,
                                                String lastPkValue, int chunkSize,
                                                CompletableFuture<List<Map<String, Object>>> readAheadFuture) {
        if (readAheadFuture != null) {
            try {
                return readAheadFuture.get();
            } catch (Exception e) {
                Throwable cause = e.getCause() != null ? e.getCause() : e;
                throw new DatashifterException("Read-ahead failed on " + pt.getSourceTable() + ": " + cause.getMessage());
            }
        }
        try {
            com.datashifter.adapter.sdk.AdapterConfig srcConfig = enrichSourceAdapterConfig(
                    adapterExecutionManager.parseConfig(ctx.getPipeline().getSourceConfig()), ctx);
            com.datashifter.adapter.sdk.DataReader srcReader = adapterExecutionManager.getReader(ctx.getPipeline().getSourceAdapterId(), srcConfig);
            List<com.datashifter.adapter.sdk.DataRecord> records = srcReader.readChunk(srcConfig, pt.getSourceTable(), pkColumn, lastPkValue, chunkSize);
            return adapterExecutionBridge.fromDataRecords(records);
        } catch (Exception ex) {
            throw new DatashifterException("Source adapter read failed on " + pt.getSourceTable() + ": " + ex.getMessage(), ex);
        }
    }

    private CompletableFuture<List<Map<String, Object>>> startReadAhead(ExecutionContext ctx, PipelineTable pt,
                                                                        String pkColumn, String readAheadPk, int nextChunkSize) {
        final String srcAdapterId = ctx.getPipeline().getSourceAdapterId();
        final String srcAdapterCfg = ctx.getPipeline().getSourceConfig();
        return CompletableFuture.supplyAsync(() -> {
            try {
                com.datashifter.adapter.sdk.AdapterConfig cfg = enrichSourceAdapterConfig(
                        adapterExecutionManager.parseConfig(srcAdapterCfg), ctx);
                com.datashifter.adapter.sdk.DataReader r = adapterExecutionManager.getReader(srcAdapterId, cfg);
                List<com.datashifter.adapter.sdk.DataRecord> recs = r.readChunk(cfg, pt.getSourceTable(), pkColumn, readAheadPk, nextChunkSize);
                return adapterExecutionBridge.fromDataRecords(recs);
            } catch (Exception e) {
                throw new RuntimeException("Adapter read-ahead failed on " + pt.getSourceTable() + ": " + e.getMessage(), e);
            }
        });
    }

    private com.datashifter.adapter.sdk.AdapterConfig enrichSourceAdapterConfig(
            com.datashifter.adapter.sdk.AdapterConfig cfg, ExecutionContext ctx) {
        Object existingSchema = cfg.get("schemaName");
        if ((existingSchema == null || existingSchema.toString().isBlank()) && ctx.getSourceConfig() != null) {
            String fallbackSchema = ctx.getSourceConfig().getSchemaName();
            if (fallbackSchema == null || fallbackSchema.isBlank()) {
                fallbackSchema = ctx.getSourceConfig().getUsername();
            }
            if (fallbackSchema != null && !fallbackSchema.isBlank()) {
                Map<String, Object> mutableProps = new java.util.HashMap<>(cfg.getProperties());
                mutableProps.put("schemaName", fallbackSchema.toUpperCase());
                mutableProps.put("schema", fallbackSchema.toUpperCase());
                return new com.datashifter.adapter.sdk.AdapterConfig(mutableProps);
            }
        }
        return cfg;
    }

    private List<Map<String, Object>> mapAndWriteTargets(ExecutionContext ctx, PipelineTable pt,
                                                           List<Map<String, Object>> filteredRecords, long chunkNumber) {
        List<Map<String, Object>> lastTargetRecords = List.of();
        for (TargetTableMapping ttm : pt.getTargetTableMappings()) {
            TargetTableContext ttc = ctx.getTargetTableContexts().get(ttm.getId());
            if (ttc == null) {
                log.warn("No target context for TTM {}, skipping", ttm.getId());
                continue;
            }

            long tw0 = System.currentTimeMillis();
            ColumnMapperService.BatchMappingResult mappingResult;
            try {
                TransformationExecutionContextHolder.set(TransformationExecutionContext.builder()
                        .pipelineId(ctx.getPipelineId())
                        .executionLogId(ctx.getExecutionLogId())
                        .sourceTable(pt.getSourceTable())
                        .targetTable(ttc.getTargetTable())
                        .chunkNumber(chunkNumber)
                        .executionContext(ctx)
                        .build());
                mappingResult = columnMapperService.mapBatch(filteredRecords, ttc.getColumnMappings());
            } finally {
                TransformationExecutionContextHolder.clear();
            }

            errorHandler.handleMappingErrors(ctx, pt, ttm, mappingResult, chunkNumber);
            List<Map<String, Object>> targetRecords = mappingResult.getTargetRecords();
            if (!filteredRecords.isEmpty() && targetRecords.isEmpty()) {
                throw new DatashifterException(
                        "Column mapping produced 0 target records for " + ttc.getTargetTable()
                        + " (configured mappings: " + (ttc.getColumnMappings() != null ? ttc.getColumnMappings().size() : 0) + ")");
            }
            long tw1 = System.currentTimeMillis();

            WriteResult result;
            com.datashifter.adapter.sdk.AdapterConfig adapterConfig = adapterExecutionManager.parseConfig(ctx.getPipeline().getTargetConfig());
            try {
                if (ctx.getTargetConfig() != null) {
                    Map<String, Object> enriched = new java.util.HashMap<>(adapterConfig.getProperties());
                    if (ctx.getTargetConfig().getHost() != null) enriched.put("host", ctx.getTargetConfig().getHost());
                    if (ctx.getTargetConfig().getDatabaseName() != null) enriched.put("databaseName", ctx.getTargetConfig().getDatabaseName());
                    if (ctx.getTargetConfig().getPassword() != null) enriched.put("password", ctx.getTargetConfig().getPassword());
                    if (!enriched.containsKey("spannerMode") && System.getenv("DATASHIFTER_SPANNER_MODE") != null) {
                        enriched.put("spannerMode", System.getenv("DATASHIFTER_SPANNER_MODE"));
                    }
                    if (!enriched.containsKey("emulatorHost") && System.getenv("SPANNER_EMULATOR_HOST") != null) {
                        enriched.put("emulatorHost", System.getenv("SPANNER_EMULATOR_HOST"));
                    }
                    adapterConfig = new com.datashifter.adapter.sdk.AdapterConfig(enriched);
                }
                com.datashifter.adapter.sdk.DataWriter writer = adapterExecutionManager.getWriter(ctx.getPipeline().getTargetAdapterId(), adapterConfig);
                com.datashifter.adapter.sdk.WriteMode sdkWriteMode = resolveWriteMode(ttc.getWriteMode());
                com.datashifter.adapter.sdk.WriteResult sdkResult = adapterExecutionBridge.writeBatch(
                        writer, adapterConfig, ttc.getTargetTable(), targetRecords, sdkWriteMode, ttc.getPrimaryKeyColumn());
                result = adapterExecutionBridge.toConnectorWriteResult(sdkResult);
                if (!targetRecords.isEmpty() && result.getSuccessCount() == 0 && result.getFailureCount() == 0) {
                    throw new DatashifterException("Target adapter wrote 0 rows for " + ttc.getTargetTable()
                            + " (targetRecords=" + targetRecords.size() + ", firstRowCols=" + targetRecords.get(0).size() + ")");
                }
            } catch (Exception ex) {
                log.error("Target adapter write error on {}: {}", ttc.getTargetTable(), ex.getMessage(), ex);
                if (Boolean.TRUE.equals(ctx.getPipeline().getIgnoreExceptions())) {
                    int rowSuccess = 0;
                    List<WriteResult.FailedRecord> rowFailures = new java.util.ArrayList<>();
                    com.datashifter.adapter.sdk.DataWriter rowWriter = adapterExecutionManager.getWriter(ctx.getPipeline().getTargetAdapterId(), adapterConfig);
                    com.datashifter.adapter.sdk.WriteMode rowWriteMode = resolveWriteMode(ttc.getWriteMode());
                    for (Map<String, Object> rec : targetRecords) {
                        try {
                            com.datashifter.adapter.sdk.WriteResult rowSdkResult = adapterExecutionBridge.writeBatch(
                                    rowWriter, adapterConfig, ttc.getTargetTable(), List.of(rec), rowWriteMode, ttc.getPrimaryKeyColumn());
                            WriteResult rowResult = adapterExecutionBridge.toConnectorWriteResult(rowSdkResult);
                            if (rowResult.getFailureCount() > 0 && rowResult.getFailedRecords() != null && !rowResult.getFailedRecords().isEmpty()) {
                                rowFailures.addAll(rowResult.getFailedRecords());
                            } else {
                                rowSuccess++;
                            }
                        } catch (Exception rowEx) {
                            rowFailures.add(WriteResult.FailedRecord.builder()
                                    .record(rec)
                                    .errorMessage("Target adapter write failed on " + ttc.getTargetTable() + ": " + rowEx.getMessage())
                                    .errorType(rowEx.getClass().getSimpleName())
                                    .build());
                        }
                    }
                    result = WriteResult.builder()
                            .totalRecords(targetRecords.size())
                            .successCount(rowSuccess)
                            .failureCount(rowFailures.size())
                            .failedRecords(rowFailures)
                            .build();
                } else {
                    result = WriteResult.builder()
                            .totalRecords(targetRecords.size())
                            .successCount(0)
                            .failureCount(targetRecords.size())
                            .failedRecords(List.of(WriteResult.FailedRecord.builder()
                                    .record(targetRecords.isEmpty() ? Map.of() : targetRecords.get(0))
                                    .errorMessage("Target adapter write failed on " + ttc.getTargetTable() + ": " + ex.getMessage())
                                    .errorType(ex.getClass().getSimpleName())
                                    .build()))
                            .build();
                }
            }
            long tw2 = System.currentTimeMillis();

            errorHandler.handleWriteResult(ctx, pt, ttm, result, chunkNumber);
            lastTargetRecords = targetRecords;

            if (chunkNumber < 10) {
                log.info("PERF-DETAIL chunk={}: map={}ms write={}ms", chunkNumber, tw1 - tw0, tw2 - tw1);
            }
        }
        return lastTargetRecords;
    }

    private com.datashifter.adapter.sdk.WriteMode resolveWriteMode(String writeMode) {
        String modeStr = writeMode != null ? writeMode.toUpperCase() : "INSERT_ONLY";
        return switch (modeStr) {
            case "UPSERT" -> com.datashifter.adapter.sdk.WriteMode.UPSERT;
            case "UPDATE_ONLY" -> com.datashifter.adapter.sdk.WriteMode.UPDATE_ONLY;
            case "REPLACE", "OVERWRITE", "TRUNCATE_INSERT" -> com.datashifter.adapter.sdk.WriteMode.REPLACE;
            case "INSERT_IGNORE" -> com.datashifter.adapter.sdk.WriteMode.INSERT_IGNORE;
            default -> com.datashifter.adapter.sdk.WriteMode.INSERT_ONLY;
        };
    }

    private String extractLastPk(List<Map<String, Object>> records, String pkColumn) {
        if (records.isEmpty() || pkColumn == null) return null;
        Object lastVal = records.get(records.size() - 1).get(pkColumn);
        return lastVal != null ? lastVal.toString() : null;
    }
}
