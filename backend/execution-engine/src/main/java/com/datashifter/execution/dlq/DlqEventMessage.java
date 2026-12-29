package com.datashifter.execution.dlq;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * DTO representing a failed record event sent to the Dead Letter Queue (DLQ).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DlqEventMessage {
    private String errorId;
    private String pipelineId;
    private String executionLogId;
    private String sourceTable;
    private String targetTable;
    private long chunkNumber;
    private long rowNumber;
    private String errorType;
    private String errorMessage;
    private String sourceRecord;
    private Instant timestamp;
}
