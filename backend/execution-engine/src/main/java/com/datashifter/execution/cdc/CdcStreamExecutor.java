package com.datashifter.execution.cdc;

import com.datashifter.common.cdc.*;
import com.datashifter.common.enums.DatabaseType;
import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.models.Connection;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.models.PipelineTable;
import com.datashifter.connector.cdc.checkpoint.CdcCheckpointManager;
import com.datashifter.connector.cdc.replay.CdcMicroBatchAggregator;
import com.datashifter.connector.cdc.replay.CdcReplayCoordinator;
import com.datashifter.connector.cdc.segregation.CdcSegregationEngine;
import com.datashifter.connector.factories.CdcSourceReaderFactory;
import com.datashifter.connector.spi.interfaces.ConnectionConfig;
import com.datashifter.execution.adapters.AdapterExecutionBridge;
import com.datashifter.execution.adapters.AdapterExecutionManager;
import com.datashifter.execution.consumers.CommandRegistry;
import com.datashifter.execution.repositories.ExecutionConnectionRepository;
import com.datashifter.execution.repositories.ExecutionPipelineRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * Executes continuous, real-time Change Data Capture (CDC) replication.
 * Manages the endless streaming lifecycle, event polling, segregation filtering,
 * micro-batch target replay, dual-tier checkpointing, and PAUSE/RESUME/STOP commands.
 */
@Component
@RequiredArgsConstructor(onConstructor_ = @Autowired)
@Slf4j
public class CdcStreamExecutor {

    private final ExecutionPipelineRepository pipelineRepo;
    private final ExecutionConnectionRepository connectionRepo;
    private final CdcSourceReaderFactory readerFactory;
    private final CommandRegistry commandRegistry;
    private final AdapterExecutionManager adapterExecutionManager;
    private final AdapterExecutionBridge adapterExecutionBridge;
    private final CdcEventProcessor eventProcessor;

    public CdcStreamExecutor(ExecutionPipelineRepository pipelineRepo,
                             ExecutionConnectionRepository connectionRepo,
                             CdcSourceReaderFactory readerFactory,
                             CdcCheckpointManager checkpointManager,
                             CdcReplayCoordinator replayCoordinator,
                             CommandRegistry commandRegistry,
                             KafkaTemplate<String, Object> kafkaTemplate) {
        this(
                pipelineRepo,
                connectionRepo,
                readerFactory,
                commandRegistry,
                null,
                new AdapterExecutionBridge(),
                new CdcEventProcessor(checkpointManager, replayCoordinator, kafkaTemplate, new AdapterExecutionBridge())
        );
    }

    public void executeCdcStream(Pipeline pipeline, String executionLogId) {
        String pipelineId = pipeline.getId();
        log.info("=== Starting CDC Stream Execution for pipeline: {} ===", pipelineId);

        // 1. Mark pipeline as RUNNING
        pipeline.setStatus(PipelineStatus.RUNNING);
        pipelineRepo.saveAndFlush(pipeline);
        eventProcessor.publishStatus(pipelineId, executionLogId, PipelineStatus.VALIDATED, PipelineStatus.RUNNING, "CDC stream started");

        // 2. Resolve connections and build target connection config
        Connection sourceConn = pipeline.getSourceConnectionId() != null
                ? connectionRepo.findById(pipeline.getSourceConnectionId()).orElse(null)
                : null;
        Connection targetConn = pipeline.getTargetConnectionId() != null
                ? connectionRepo.findById(pipeline.getTargetConnectionId()).orElse(null)
                : null;

        ConnectionConfig targetConfig = targetConn != null
                ? eventProcessor.toConnectionConfig(targetConn, pipeline.getTargetPoolSize(), pipeline)
                : ConnectionConfig.builder().build();

        com.datashifter.adapter.sdk.DataWriter targetAdapterWriter = null;
        com.datashifter.adapter.sdk.AdapterConfig targetAdapterConfig = null;
        if (pipeline.getTargetAdapterId() != null && !pipeline.getTargetAdapterId().isBlank()
                && !"oracle-writer".equalsIgnoreCase(pipeline.getTargetAdapterId())
                && !"postgres-writer".equalsIgnoreCase(pipeline.getTargetAdapterId())) {
            targetAdapterConfig = adapterExecutionManager.parseConfig(pipeline.getTargetConfig());
            targetAdapterWriter = adapterExecutionManager.getWriter(pipeline.getTargetAdapterId(), targetAdapterConfig);
            log.info("Initialized CDC target adapter: {}", pipeline.getTargetAdapterId());
        }

        com.datashifter.adapter.sdk.DataReader sourceAdapterReader = null;
        com.datashifter.adapter.sdk.AdapterConfig sourceAdapterConfig;
        CdcSourceReader reader = null;

        if (pipeline.getSourceAdapterId() != null && "postgres-wal-reader".equalsIgnoreCase(pipeline.getSourceAdapterId())) {
            reader = readerFactory.getReader(DatabaseType.POSTGRESQL);
            log.info("Initialized built-in PostgreSQL WAL reader for pipeline {}", pipelineId);
        } else if (pipeline.getSourceAdapterId() != null && !pipeline.getSourceAdapterId().isBlank()) {
            sourceAdapterConfig = adapterExecutionManager.parseConfig(pipeline.getSourceConfig());
            sourceAdapterReader = adapterExecutionManager.getReader(pipeline.getSourceAdapterId(), sourceAdapterConfig);
            log.info("Initialized CDC source adapter: {}", pipeline.getSourceAdapterId());
        }

        // 3. Resolve starting position (Resume from Checkpoint if exists, else snapshot SCN)
        CdcPosition startPosition = eventProcessor.resolveStartingPosition(pipeline);

        // 4. Configure table segregation and reader
        Set<String> selectedTables = pipeline.getPipelineTables().stream()
                .map(PipelineTable::getSourceTable)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        CdcSegregationEngine segregationEngine = eventProcessor.buildSegregationEngine(pipeline);

        int batchSize = pipeline.getCdcBatchSize() != null ? pipeline.getCdcBatchSize() : 500;
        int flushIntervalMs = pipeline.getCdcFlushIntervalMs() != null ? pipeline.getCdcFlushIntervalMs() : 200;

        String rawPattern = pipeline.getCdcFilePattern() != null ? pipeline.getCdcFilePattern() : ".*";
        if (rawPattern.contains("*") && !rawPattern.contains(".*")) {
            rawPattern = rawPattern.replaceAll("(?<!\\.)\\*", ".*");
        }
        String walDir = pipeline.getCdcDirectoryPath() != null && !pipeline.getCdcDirectoryPath().isBlank()
                ? pipeline.getCdcDirectoryPath() : "/tmp/wal";

        CdcReaderConfig readerConfig = CdcReaderConfig.builder()
                .pipelineId(pipelineId)
                .directoryPath(walDir)
                .filePattern(rawPattern)
                .batchSize(batchSize)
                .startingPosition(startPosition)
                .targetTableNames(selectedTables)
                .build();

        if (sourceAdapterReader == null && reader == null && sourceConn != null) {
            DatabaseType readerDbType = sourceConn.getDbType();
            if ("POSTGRES_WAL".equalsIgnoreCase(pipeline.getCdcLogType())) {
                readerDbType = DatabaseType.POSTGRESQL;
            } else if ("ORACLE_TRAIL".equalsIgnoreCase(pipeline.getCdcLogType())) {
                readerDbType = DatabaseType.ORACLE;
            }
            reader = readerFactory.getReader(readerDbType);
        }

        CdcMicroBatchAggregator aggregator = new CdcMicroBatchAggregator(batchSize, flushIntervalMs);

        Instant streamStartedAt = Instant.now();
        AtomicLong totalEventsProcessed = new AtomicLong(0);
        AtomicLong totalInserts = new AtomicLong(0);
        AtomicLong totalUpdates = new AtomicLong(0);
        AtomicLong totalDeletes = new AtomicLong(0);
        AtomicLong totalFiltered = new AtomicLong(0);
        long lastProgressPublishMs = System.currentTimeMillis();

        boolean previewEnabled = pipeline.getPreviewInflightRecords() == null || Boolean.TRUE.equals(pipeline.getPreviewInflightRecords());
        List<Map<String, Object>> inflightBuffer = Collections.synchronizedList(new ArrayList<>());
        boolean firstBatchPublished = false;

        try {
            if (reader != null) {
                reader.open(readerConfig);
                log.info("CDC source reader opened for pipeline {} at position {}", pipelineId, startPosition);
            }

            while (!Thread.currentThread().isInterrupted()) {
                if (commandRegistry.isPauseRequested(pipelineId)) {
                    handleCommandStopOrPause(pipeline, executionLogId, aggregator, targetConfig, reader,
                            totalEventsProcessed, totalInserts, totalUpdates, totalDeletes,
                            targetAdapterWriter, targetAdapterConfig, PipelineStatus.PAUSED, "CDC paused by user");
                    return;
                }

                if (commandRegistry.isStopRequested(pipelineId)) {
                    handleCommandStopOrPause(pipeline, executionLogId, aggregator, targetConfig, reader,
                            totalEventsProcessed, totalInserts, totalUpdates, totalDeletes,
                            targetAdapterWriter, targetAdapterConfig, PipelineStatus.ERRORED, "CDC stopped by user");
                    return;
                }

                List<CdcEvent> rawEvents = pollRawEvents(sourceAdapterReader, reader, batchSize, pipelineId);
                eventProcessor.processRawEvents(rawEvents, segregationEngine, aggregator, previewEnabled, inflightBuffer, totalFiltered);

                if (aggregator.shouldFlush()) {
                    eventProcessor.flushAggregator(aggregator, targetConfig, pipelineId, totalEventsProcessed,
                            totalInserts, totalUpdates, totalDeletes, targetAdapterWriter, targetAdapterConfig);
                    CdcPosition pos = (reader != null) ? reader.getCurrentPosition() : null;
                    eventProcessor.publishProgress(pipelineId, executionLogId, totalEventsProcessed.get(), streamStartedAt, pos,
                            eventProcessor.getInflightSnapshot(inflightBuffer),
                            totalInserts.get(), totalUpdates.get(), totalDeletes.get(), totalFiltered.get());
                    lastProgressPublishMs = System.currentTimeMillis();
                } else if (rawEvents == null || rawEvents.isEmpty()) {
                    try {
                        Thread.sleep(50);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }

                long now = System.currentTimeMillis();
                if ((!firstBatchPublished && !inflightBuffer.isEmpty()) || (now - lastProgressPublishMs >= 1000)) {
                    CdcPosition pos = (reader != null) ? reader.getCurrentPosition() : null;
                    eventProcessor.publishProgress(pipelineId, executionLogId, totalEventsProcessed.get(), streamStartedAt, pos,
                            eventProcessor.getInflightSnapshot(inflightBuffer),
                            totalInserts.get(), totalUpdates.get(), totalDeletes.get(), totalFiltered.get());
                    firstBatchPublished = true;
                    lastProgressPublishMs = now;
                }
            }

        } catch (Exception e) {
            log.error("Fatal exception in CDC stream execution for pipeline {}: {}", pipelineId, e.getMessage(), e);
            try {
                eventProcessor.flushAggregator(aggregator, targetConfig, pipelineId, totalEventsProcessed,
                        totalInserts, totalUpdates, totalDeletes, targetAdapterWriter, targetAdapterConfig);
                CdcPosition pos = (reader != null) ? reader.getCurrentPosition() : null;
                eventProcessor.checkpointDurable(pipelineId, pos, totalEventsProcessed.get());
            } catch (Exception flushErr) {
                log.warn("Failed to flush during error shutdown: {}", flushErr.getMessage());
            }
            pipeline.setStatus(PipelineStatus.ERRORED);
            pipelineRepo.saveAndFlush(pipeline);
            eventProcessor.publishStatus(pipelineId, executionLogId, PipelineStatus.RUNNING, PipelineStatus.ERRORED, e.getMessage());
        } finally {
            closeResources(pipelineId, sourceAdapterReader, targetAdapterWriter, reader);
        }
    }

    private void handleCommandStopOrPause(Pipeline pipeline, String executionLogId,
                                          CdcMicroBatchAggregator aggregator, ConnectionConfig targetConfig,
                                          CdcSourceReader reader, AtomicLong totalEventsProcessed,
                                          AtomicLong totalInserts, AtomicLong totalUpdates, AtomicLong totalDeletes,
                                          com.datashifter.adapter.sdk.DataWriter targetAdapterWriter,
                                          com.datashifter.adapter.sdk.AdapterConfig targetAdapterConfig,
                                          PipelineStatus targetStatus, String reason) {
        String pipelineId = pipeline.getId();
        log.info("CDC pipeline {} received {} request. Committing state...", pipelineId, targetStatus);
        eventProcessor.flushAggregator(aggregator, targetConfig, pipelineId, totalEventsProcessed,
                totalInserts, totalUpdates, totalDeletes, targetAdapterWriter, targetAdapterConfig);
        CdcPosition pos = (reader != null) ? reader.getCurrentPosition() : null;
        eventProcessor.checkpointDurable(pipelineId, pos, totalEventsProcessed.get());
        commandRegistry.clearCommand(pipelineId);

        pipeline.setStatus(targetStatus);
        pipelineRepo.saveAndFlush(pipeline);
        eventProcessor.publishStatus(pipelineId, executionLogId, PipelineStatus.RUNNING, targetStatus, reason);
    }

    private List<CdcEvent> pollRawEvents(com.datashifter.adapter.sdk.DataReader sourceAdapterReader,
                                         CdcSourceReader reader, int batchSize, String pipelineId) throws Exception {
        if (sourceAdapterReader != null) {
            List<com.datashifter.adapter.sdk.DataRecord> records = sourceAdapterReader.poll(batchSize, Duration.ofMillis(100));
            List<CdcEvent> rawEvents = new ArrayList<>();
            if (records != null) {
                for (com.datashifter.adapter.sdk.DataRecord r : records) {
                    CdcEvent evt = adapterExecutionBridge.dataRecordToCdcEvent(r);
                    if (evt != null) {
                        if (evt.getPipelineId() == null) evt.setPipelineId(pipelineId);
                        rawEvents.add(evt);
                    }
                }
            }
            return rawEvents;
        }
        if (reader != null) {
            return reader.poll(batchSize, Duration.ofMillis(100));
        }
        return Collections.emptyList();
    }

    private void closeResources(String pipelineId,
                                com.datashifter.adapter.sdk.DataReader sourceAdapterReader,
                                com.datashifter.adapter.sdk.DataWriter targetAdapterWriter,
                                CdcSourceReader reader) {
        if (sourceAdapterReader != null) {
            adapterExecutionManager.close(sourceAdapterReader);
        }
        if (targetAdapterWriter != null) {
            adapterExecutionManager.close(targetAdapterWriter);
        }
        if (reader != null) {
            try {
                reader.close();
            } catch (Exception closeErr) {
                log.warn("Error closing CDC reader for pipeline {}: {}", pipelineId, closeErr.getMessage());
            }
        }
    }
}
