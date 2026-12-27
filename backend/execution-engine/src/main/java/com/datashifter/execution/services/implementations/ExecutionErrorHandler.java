package com.datashifter.execution.services.implementations;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.datashifter.common.enums.ErrorType;
import com.datashifter.common.events.KafkaTopics;
import com.datashifter.common.events.PipelineEvents.ErrorEvent;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.models.PipelineTable;
import com.datashifter.common.models.TargetTableMapping;
import com.datashifter.common.util.ErrorTypeResolver;
import com.datashifter.connector.spi.interfaces.WriteResult;
import com.datashifter.execution.contexts.ExecutionContext;
import com.datashifter.execution.dlq.DlqEventMessage;
import com.datashifter.execution.dlq.DlqFailureHandler;
import com.datashifter.execution.utils.ErrorMessageEnricher;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Handles mapping and write errors during batch execution, including
 * error threshold enforcement and Kafka error event publishing.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ExecutionErrorHandler {

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final DlqFailureHandler dlqFailureHandler;

    public void handleMappingErrors(ExecutionContext ctx, PipelineTable pt,
                                    TargetTableMapping ttm, ColumnMapperService.BatchMappingResult mappingResult,
                                    long chunkNumber) {
        if (mappingResult.getFailedRecords() == null || mappingResult.getFailedRecords().isEmpty()) return;

        boolean ignoreExceptions = Boolean.TRUE.equals(ctx.getPipeline().getIgnoreExceptions());
        boolean logSourceRow = Boolean.TRUE.equals(ctx.getPipeline().getLogSourceRow());
        int maxThreshold = ctx.getPipeline().getMaxErrorThreshold() != null ? ctx.getPipeline().getMaxErrorThreshold() : 1000;

        for (ColumnMapperService.FailedMappingRecord failed : mappingResult.getFailedRecords()) {
            if (failed.getTargetRecord() == null) continue;

            String errMsg = failed.getColumnErrors().isEmpty()
                    ? "Transformation error"
                    : failed.getColumnErrors().get(0).getErrorMessage();

            if (!ignoreExceptions) {
                ctx.incrementErrors(1);
                publishErrorEvent(ctx, pt, ttm, chunkNumber, ErrorType.TRANSFORMATION_FAILED, errMsg,
                        logSourceRow ? serializeRecord(failed.getSourceRecord()) : null, true);
                throw new DatashifterException(String.format(
                        "Transformation failed on %s → %s at chunk %d: %s. Pipeline stopped (ignoreExceptions=false).",
                        pt.getSourceTable(), ttm.getTargetTable(), chunkNumber, errMsg));
            }

            long errorCount = ctx.incrementErrors(1);
            boolean thresholdExceeded = maxThreshold > 0 && errorCount >= maxThreshold;
            publishErrorEvent(ctx, pt, ttm, chunkNumber, ErrorType.TRANSFORMATION_FAILED, errMsg,
                    logSourceRow ? serializeRecord(failed.getSourceRecord()) : null, thresholdExceeded);

            if (thresholdExceeded) {
                throw new DatashifterException(String.format(
                        "Error threshold exceeded: %d errors (max: %d). Pipeline stopped. Last error: %s",
                        errorCount, maxThreshold, errMsg));
            }
        }
    }

    public void handleWriteResult(ExecutionContext ctx, PipelineTable pt,
                                  TargetTableMapping ttm, WriteResult result, long chunkNumber) {
        if (result.getFailureCount() == 0) return;

        boolean ignoreExceptions = Boolean.TRUE.equals(ctx.getPipeline().getIgnoreExceptions());
        boolean logSourceRow = Boolean.TRUE.equals(ctx.getPipeline().getLogSourceRow());

        if (!ignoreExceptions) {
            ctx.incrementErrors(1);
            WriteResult.FailedRecord first = result.getFailedRecords().isEmpty() ? null : result.getFailedRecords().get(0);
            String firstError = first != null
                    ? ErrorMessageEnricher.enrich(first.getErrorMessage(), first.getRecord(), pt.getSourceTable(), ttm.getTargetTable())
                    : "Unknown write error";

            log.error("WRITE ERROR (stopping): pipeline={}, table={} → {}, chunk={}, failures={}, firstError={}",
                    ctx.getPipelineId(), pt.getSourceTable(), ttm.getTargetTable(), chunkNumber, result.getFailureCount(), firstError);

            publishErrorEvent(ctx, pt, ttm, chunkNumber,
                    first != null ? ErrorTypeResolver.resolveErrorType(first.getErrorType(), first.getErrorMessage()) : ErrorType.WRITE_FAILED,
                    String.format("%d rows failed in chunk %d. First error: %s", result.getFailureCount(), chunkNumber, firstError),
                    logSourceRow && first != null ? serializeRecord(first.getRecord()) : null, true);

            throw new DatashifterException(String.format(
                    "Write failed: %d errors on %s → %s at chunk %d. First error: %s. Pipeline stopped (ignoreExceptions=false).",
                    result.getFailureCount(), pt.getSourceTable(), ttm.getTargetTable(), chunkNumber, firstError));
        }

        int maxThreshold = ctx.getPipeline().getMaxErrorThreshold() != null ? ctx.getPipeline().getMaxErrorThreshold() : 1000;
        for (WriteResult.FailedRecord failed : result.getFailedRecords()) {
            long errorCount = ctx.incrementErrors(1);
            boolean thresholdExceeded = maxThreshold > 0 && errorCount >= maxThreshold;
            String enrichedMessage = ErrorMessageEnricher.enrich(
                    failed.getErrorMessage(), failed.getRecord(), pt.getSourceTable(), ttm.getTargetTable());

            log.error("WRITE ERROR: pipeline={}, table={} → {}, chunk={}, errorCount={}/{}, error={}",
                    ctx.getPipelineId(), pt.getSourceTable(), ttm.getTargetTable(), chunkNumber, errorCount, maxThreshold, enrichedMessage);

            ErrorType resolvedType = ErrorTypeResolver.resolveErrorType(failed.getErrorType(), failed.getErrorMessage());
            String serializedRecord = serializeRecord(failed.getRecord());
            String errorId = UUID.randomUUID().toString();
            publishErrorEvent(ctx, pt, ttm, chunkNumber, resolvedType, enrichedMessage,
                    logSourceRow ? serializedRecord : null, thresholdExceeded, errorId);

            dlqFailureHandler.handleFailure(ctx.getPipeline(), DlqEventMessage.builder()
                    .errorId(errorId)
                    .pipelineId(ctx.getPipelineId())
                    .executionLogId(ctx.getExecutionLogId())
                    .sourceTable(pt.getSourceTable())
                    .targetTable(ttm.getTargetTable())
                    .sourceRecord(serializedRecord)
                    .errorType(resolvedType.name())
                    .errorMessage(enrichedMessage)
                    .chunkNumber(chunkNumber)
                    .timestamp(Instant.now())
                    .build());

            if (thresholdExceeded) {
                throw new DatashifterException(String.format(
                        "Error threshold exceeded: %d errors (max: %d). Pipeline stopped. First error: %s",
                        errorCount, maxThreshold, enrichedMessage));
            }
        }
    }

    private void publishErrorEvent(ExecutionContext ctx, PipelineTable pt, TargetTableMapping ttm,
                                   long chunkNumber, ErrorType errorType, String errorMessage,
                                   String sourceRowData, boolean pipelineStopped) {
        publishErrorEvent(ctx, pt, ttm, chunkNumber, errorType, errorMessage, sourceRowData, pipelineStopped, null);
    }

    private void publishErrorEvent(ExecutionContext ctx, PipelineTable pt, TargetTableMapping ttm,
                                   long chunkNumber, ErrorType errorType, String errorMessage,
                                   String sourceRowData, boolean pipelineStopped, String errorId) {
        kafkaTemplate.send(KafkaTopics.PIPELINE_ERRORS, ErrorEvent.builder()
                .errorId(errorId)
                .pipelineId(ctx.getPipelineId())
                .executionLogId(ctx.getExecutionLogId())
                .errorType(errorType)
                .sourceTable(pt.getSourceTable())
                .targetTable(ttm.getTargetTable())
                .chunkNumber(chunkNumber)
                .errorMessage(errorMessage)
                .sourceRowData(sourceRowData)
                .pipelineStopped(pipelineStopped)
                .timestamp(Instant.now())
                .build());
    }

    private String serializeRecord(Map<String, Object> record) {
        try {
            return objectMapper.writeValueAsString(record);
        } catch (Exception e) {
            return record.toString();
        }
    }
}
