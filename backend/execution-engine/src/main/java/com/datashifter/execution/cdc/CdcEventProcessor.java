package com.datashifter.execution.cdc;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.datashifter.common.cdc.CdcEvent;
import com.datashifter.common.cdc.CdcPosition;
import com.datashifter.common.cdc.CdcWriteResult;
import com.datashifter.common.enums.CdcOperationType;
import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.events.KafkaTopics;
import com.datashifter.common.events.PipelineEvents.ProgressEvent;
import com.datashifter.common.events.PipelineEvents.StatusChangeEvent;
import com.datashifter.common.models.ColumnMapping;
import com.datashifter.common.models.Connection;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.models.PipelineTable;
import com.datashifter.common.models.TargetTableMapping;
import com.datashifter.common.utils.EncryptionUtil;
import com.datashifter.connector.cdc.checkpoint.CdcCheckpointManager;
import com.datashifter.connector.cdc.replay.CdcMicroBatchAggregator;
import com.datashifter.connector.cdc.replay.CdcReplayCoordinator;
import com.datashifter.connector.cdc.segregation.CdcColumnTransformation;
import com.datashifter.connector.cdc.segregation.CdcOperationFilter;
import com.datashifter.connector.cdc.segregation.CdcSegregationEngine;
import com.datashifter.connector.cdc.segregation.CdcTableFilter;
import com.datashifter.connector.cdc.segregation.CdcTableMappingConfig;
import com.datashifter.connector.spi.interfaces.ConnectionConfig;
import com.datashifter.execution.adapters.AdapterExecutionBridge;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Helper component for CDC event segregation, micro-batch flushing,
 * checkpointing, status/progress publishing, and connection config building.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CdcEventProcessor {

    private final CdcCheckpointManager checkpointManager;
    private final CdcReplayCoordinator replayCoordinator;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final AdapterExecutionBridge adapterExecutionBridge;

    public CdcSegregationEngine buildSegregationEngine(Pipeline pipeline) {
        Set<String> selectedTables = pipeline.getPipelineTables().stream()
                .map(PipelineTable::getSourceTable)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        CdcTableFilter tableFilter = selectedTables.isEmpty()
                ? CdcTableFilter.allowAll()
                : new CdcTableFilter(selectedTables);

        List<CdcTableMappingConfig> tableMappingConfigs = new ArrayList<>();
        if (pipeline.getPipelineTables() != null) {
            for (PipelineTable pt : pipeline.getPipelineTables()) {
                String srcTable = pt.getSourceTable();
                String srcSchema = "public";
                if (srcTable != null && srcTable.contains(".")) {
                    String[] parts = srcTable.split("\\.", 2);
                    srcSchema = parts[0];
                    srcTable = parts[1];
                }
                if (pt.getTargetTableMappings() != null) {
                    for (TargetTableMapping ttm : pt.getTargetTableMappings()) {
                        List<CdcColumnTransformation> colTransforms = new ArrayList<>();
                        if (ttm.getColumnMappings() != null) {
                            for (ColumnMapping cm : ttm.getColumnMappings()) {
                                colTransforms.add(CdcColumnTransformation.builder()
                                        .sourceColumn(cm.getSourceColumn())
                                        .targetColumn(cm.getTargetColumn())
                                        .build());
                            }
                        }
                        tableMappingConfigs.add(CdcTableMappingConfig.builder()
                                .sourceSchema(srcSchema)
                                .sourceTable(srcTable)
                                .targetTable(ttm.getTargetTable())
                                .columnMappings(colTransforms)
                                .build());
                    }
                }
            }
        }

        return new CdcSegregationEngine(
                tableFilter,
                CdcOperationFilter.allowAll(),
                tableMappingConfigs
        );
    }

    public void processRawEvents(List<CdcEvent> rawEvents,
                                 CdcSegregationEngine segregationEngine,
                                 CdcMicroBatchAggregator aggregator,
                                 boolean previewEnabled,
                                 List<Map<String, Object>> inflightBuffer,
                                 AtomicLong totalFiltered) {
        if (rawEvents == null || rawEvents.isEmpty()) {
            return;
        }
        for (CdcEvent raw : rawEvents) {
            Optional<CdcEvent> transformed = segregationEngine.filterAndTransform(raw);
            if (transformed.isPresent()) {
                CdcEvent evt = transformed.get();
                aggregator.add(evt);
                if (previewEnabled && evt.getOperationType() != CdcOperationType.BEGIN
                        && evt.getOperationType() != CdcOperationType.COMMIT) {
                    Map<String, Object> previewRow = new LinkedHashMap<>();
                    previewRow.put("id", evt.getEventId() != null ? evt.getEventId() : UUID.randomUUID().toString());
                    previewRow.put("table", evt.getTableName() != null ? evt.getTableName() : "UNKNOWN");
                    previewRow.put("op", evt.getOperationType() != null ? evt.getOperationType().name() : "INSERT");
                    Map<String, Object> rowData = (evt.getAfterData() != null && !evt.getAfterData().isEmpty())
                            ? evt.getAfterData() : evt.getBeforeData();
                    if (rowData != null) {
                        previewRow.putAll(rowData);
                    }
                    synchronized (inflightBuffer) {
                        inflightBuffer.add(previewRow);
                        if (inflightBuffer.size() > 50) {
                            inflightBuffer.remove(0);
                        }
                    }
                }
            } else {
                totalFiltered.incrementAndGet();
            }
        }
    }

    public void flushAggregator(CdcMicroBatchAggregator aggregator,
                                ConnectionConfig targetConfig,
                                String pipelineId,
                                AtomicLong totalEventsProcessed,
                                AtomicLong totalInserts,
                                AtomicLong totalUpdates,
                                AtomicLong totalDeletes,
                                com.datashifter.adapter.sdk.DataWriter targetAdapterWriter,
                                com.datashifter.adapter.sdk.AdapterConfig targetAdapterConfig) {
        List<CdcEvent> batch = aggregator.drain();
        if (!batch.isEmpty()) {
            CdcWriteResult result = null;
            if (targetAdapterWriter != null) {
                try {
                    adapterExecutionBridge.applyCdcEvents(targetAdapterWriter, targetAdapterConfig, null, batch, null);
                } catch (Exception e) {
                    log.error("CDC target adapter replay failed: {}", e.getMessage(), e);
                    throw new RuntimeException("CDC adapter replay failed: " + e.getMessage(), e);
                }
            } else if (replayCoordinator != null && targetConfig != null) {
                result = replayCoordinator.replayBatch(targetConfig, batch, pipelineId);
            }
            if (result != null && (result.getAppliedInserts() > 0 || result.getAppliedUpdates() > 0 || result.getAppliedDeletes() > 0)) {
                totalInserts.addAndGet(result.getAppliedInserts());
                totalUpdates.addAndGet(result.getAppliedUpdates());
                totalDeletes.addAndGet(result.getAppliedDeletes());
            } else {
                for (CdcEvent evt : batch) {
                    if (evt.getOperationType() == CdcOperationType.INSERT) {
                        totalInserts.incrementAndGet();
                    } else if (evt.getOperationType() == CdcOperationType.UPDATE) {
                        totalUpdates.incrementAndGet();
                    } else if (evt.getOperationType() == CdcOperationType.DELETE) {
                        totalDeletes.incrementAndGet();
                    }
                }
            }
            long total = totalEventsProcessed.addAndGet(batch.size());
            log.debug("CDC replayed batch of {} events for pipeline {}. Total processed: {}, Inserts: {}, Updates: {}, Deletes: {}",
                    batch.size(), pipelineId, total, totalInserts.get(), totalUpdates.get(), totalDeletes.get());
        }
    }

    public void checkpointDurable(String pipelineId, CdcPosition position, long totalProcessed) {
        if (position != null && checkpointManager != null) {
            checkpointManager.forceDurableFlush(pipelineId, position, totalProcessed);
        }
    }

    public CdcPosition resolveStartingPosition(Pipeline pipeline) {
        if (checkpointManager != null) {
            Optional<CdcPosition> checkpointPos = checkpointManager.getResumePosition(pipeline.getId());
            if (checkpointPos.isPresent()) {
                log.info("Found existing checkpoint for CDC pipeline {}: SCN={}, file={}, offset={}",
                        pipeline.getId(), checkpointPos.get().getScn(),
                        checkpointPos.get().getSourceFile(), checkpointPos.get().getFileOffset());
                return checkpointPos.get();
            }
        }

        if (pipeline.getCdcStartingScn() != null && !pipeline.getCdcStartingScn().isBlank()) {
            String scnStr = pipeline.getCdcStartingScn().trim();
            log.info("Initializing CDC pipeline {} from configured starting SCN/LSN: {}", pipeline.getId(), scnStr);

            if (scnStr.contains("/")) {
                String[] parts = scnStr.split("/");
                if (parts.length == 2) {
                    try {
                        long high = Long.parseUnsignedLong(parts[0], 16);
                        long low = Long.parseUnsignedLong(parts[1], 16);
                        long lsn = (high << 32) | low;
                        return CdcPosition.builder()
                                .lsn(lsn)
                                .token(scnStr)
                                .build();
                    } catch (Exception ignored) {}
                }
            }

            try {
                long scn = Long.parseLong(scnStr);
                return CdcPosition.builder()
                        .scn(scn)
                        .token(scnStr)
                        .build();
            } catch (NumberFormatException e) {
                return CdcPosition.builder()
                        .token(scnStr)
                        .build();
            }
        }

        return CdcPosition.builder().build();
    }

    public void publishStatus(String pipelineId, String executionLogId,
                              PipelineStatus from, PipelineStatus to, String reason) {
        kafkaTemplate.send(KafkaTopics.PIPELINE_STATUS, StatusChangeEvent.builder()
                .pipelineId(pipelineId)
                .executionLogId(executionLogId)
                .previousStatus(from)
                .newStatus(to)
                .reason(reason)
                .timestamp(Instant.now())
                .build());
    }

    public List<Map<String, Object>> getInflightSnapshot(List<Map<String, Object>> buffer) {
        if (buffer == null || buffer.isEmpty()) return Collections.emptyList();
        synchronized (buffer) {
            int size = buffer.size();
            return new ArrayList<>(buffer.subList(Math.max(0, size - 25), size));
        }
    }

    public void publishProgress(String pipelineId, String executionLogId,
                                long totalRowsProcessed, Instant startedAt,
                                CdcPosition currentPos,
                                List<Map<String, Object>> inflightRecords,
                                long insertCount, long updateCount,
                                long deleteCount, long filteredCount) {
        long elapsedSec = Math.max(1, (Instant.now().toEpochMilli() - startedAt.toEpochMilli()) / 1000);
        long avgRate = totalRowsProcessed / elapsedSec;

        String posDisplay = (currentPos != null && currentPos.getScn() != null && currentPos.getScn() > 0)
                ? "SCN: " + currentPos.getScn()
                : (currentPos != null && currentPos.getLsn() != null && currentPos.getLsn() > 0)
                    ? "LSN: " + (currentPos.getToken() != null ? currentPos.getToken() : Long.toHexString(currentPos.getLsn()))
                    : (currentPos != null && currentPos.getToken() != null ? currentPos.getToken() : "N/A");

        kafkaTemplate.send(KafkaTopics.PIPELINE_PROGRESS, ProgressEvent.builder()
                .pipelineId(pipelineId)
                .executionLogId(executionLogId)
                .tableName("CDC_STREAM")
                .tableIndex(0)
                .totalTables(1)
                .chunkNumber(0)
                .rowsProcessedInChunk(0)
                .totalRowsProcessed(totalRowsProcessed)
                .totalRowsInTable(totalRowsProcessed)
                .overallProgress(100.0)
                .rowsPerSec(avgRate)
                .avgRowsPerSec(avgRate)
                .eta(posDisplay)
                .timestamp(Instant.now())
                .inflightRecords(inflightRecords)
                .insertCount(insertCount)
                .updateCount(updateCount)
                .deleteCount(deleteCount)
                .filteredCount(filteredCount)
                .build());
    }

    public ConnectionConfig toConnectionConfig(Connection conn, Integer poolSize, Pipeline pipeline) {
        return ConnectionConfig.builder()
                .connectionId(conn.getId())
                .dbType(conn.getDbType())
                .host(conn.getHost())
                .port(conn.getPort())
                .databaseName(conn.getDatabaseName())
                .schemaName(conn.getSchemaName())
                .username(conn.getUsername())
                .password(decryptPasswordSafe(conn.getEncryptedPassword()))
                .maxPoolSize(poolSize != null ? poolSize : 1)
                .ignoreExceptions(pipeline != null && Boolean.TRUE.equals(pipeline.getIgnoreExceptions()))
                .maxErrorThreshold(pipeline != null && pipeline.getMaxErrorThreshold() != null ? pipeline.getMaxErrorThreshold() : 1000)
                .build();
    }

    private String decryptPasswordSafe(String encryptedPassword) {
        if (encryptedPassword == null || encryptedPassword.isBlank()) return "";
        try {
            return EncryptionUtil.decrypt(encryptedPassword);
        } catch (Exception e) {
            return encryptedPassword;
        }
    }
}
