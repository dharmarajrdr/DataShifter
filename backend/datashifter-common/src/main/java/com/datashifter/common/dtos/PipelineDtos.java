package com.datashifter.common.dtos;

import com.datashifter.common.enums.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.Instant;
import java.util.List;

public class PipelineDtos {
    private PipelineDtos() {}

    /* ---------- Pipeline CRUD ---------- */

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class CreatePipelineRequest {
        @NotBlank private String name;
        private String description;
        private String namespaceId;
        private String sourceConnectionId;
        private String targetConnectionId;
        private String sourceAdapterId;
        private String targetAdapterId;
        private String sourceConfig;
        private String targetConfig;
        private PipelineStatus status;
        private Integer chunkSize;
        private WriteMode defaultWriteMode;
        private Boolean ignoreExceptions;
        private Integer maxErrorThreshold;
        private Boolean logSourceRow;
        private Boolean clearLogsOnStart;
        private Boolean dlqEnabled;
        private Integer dlqTtlHours;
        private Boolean clearDlqOnStart;
        private String dlqWebhookChannelId;
        private PipelineMode pipelineMode;
        private String cdcDirectoryPath;
        private String cdcFilePattern;
        private String cdcStartingScn;
        private String cdcLogType;
        private Integer cdcFlushIntervalMs;
        private Integer cdcBatchSize;
 
        /** Source tables with execution order */
        private List<PipelineTableRequest> tables;
 
        /** Selected target table names — creates empty TargetTableMapping entries for each source→target pair */
        private List<String> targetTables;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class UpdatePipelineRequest {
        private String name;
        private String description;
        private String namespaceId;
        private String sourceConnectionId;
        private String targetConnectionId;
        private String sourceAdapterId;
        private String targetAdapterId;
        private String sourceConfig;
        private String targetConfig;
        private PipelineStatus status;
        private List<PipelineTableRequest> tables;
        private List<String> targetTables;
        private Integer chunkSize;
        private WriteMode defaultWriteMode;
        private Boolean ignoreExceptions;
        private Integer maxErrorThreshold;
        private Boolean logSourceRow;
        private Integer sourcePoolSize;
        private Integer targetPoolSize;
        private Boolean previewInflightRecords;
        private Boolean clearLogsOnStart;
        private Boolean dlqEnabled;
        private Integer dlqTtlHours;
        private Boolean clearDlqOnStart;
        private String dlqWebhookChannelId;
        private PipelineMode pipelineMode;
        private String cdcDirectoryPath;
        private String cdcFilePattern;
        private String cdcStartingScn;
        private String cdcLogType;
        private Integer cdcFlushIntervalMs;
        private Integer cdcBatchSize;
        /** Per-table write mode overrides: list of {targetTableMappingId, writeMode} */
        private List<TableWriteModeOverride> tableWriteModeOverrides;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class TableWriteModeOverride {
        private String targetTableMappingId;
        private WriteMode writeMode;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class AddTablePairRequest {
        @NotBlank private String sourceTable;
        @NotBlank private String targetTable;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class PipelineResponse {
        private String id;
        private String name;
        private String description;
        private String namespaceId;
        private String namespaceName;
        private String sourceConnectionId;
        private String targetConnectionId;
        private String sourceAdapterId;
        private String targetAdapterId;
        private String sourceConfig;
        private String targetConfig;
        private PipelineStatus status;
        private Integer chunkSize;
        private WriteMode defaultWriteMode;
        private Boolean ignoreExceptions;
        private Integer maxErrorThreshold;
        private Boolean logSourceRow;
        private Integer sourcePoolSize;
        private Integer targetPoolSize;
        private Boolean previewInflightRecords;
        private Boolean clearLogsOnStart;
        private Boolean dlqEnabled;
        private Integer dlqTtlHours;
        private Boolean clearDlqOnStart;
        private String dlqWebhookChannelId;
        private PipelineMode pipelineMode;
        private String cdcDirectoryPath;
        private String cdcFilePattern;
        private String cdcStartingScn;
        private String cdcLogType;
        private Integer cdcFlushIntervalMs;
        private Integer cdcBatchSize;
        private List<PipelineTableResponse> tables;
        private List<String> validationErrors;
        private String workflowId;
        private String workflowName;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class PipelineSummaryResponse {
        private String id;
        private String name;
        private String namespaceId;
        private String namespaceName;
        private String sourceConnectionId;
        private String targetConnectionId;
        private String sourceAdapterId;
        private String targetAdapterId;
        private String sourceName;
        private String targetName;
        private PipelineStatus status;
        private PipelineMode pipelineMode;
        private List<String> validationErrors;
        private int tableCount;
        private double progress;
        private long rowsProcessed;
        private long totalRows;
        private String workflowId;
        private String workflowName;
        private Instant createdAt;

        /** Pipeline creator/owner — populated from auth context in Phase 2 */
        private String ownerName;
        private String ownerInitials;
        private String ownerColor;
    }

    /* ---------- Pipeline Tables ---------- */

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class PipelineTableRequest {
        @NotBlank private String sourceTable;
        @NotNull  private Integer executionOrder;
        private TableMappingType mappingType;
        private String sourceSchemaSql;
        private List<TargetTableMappingRequest> targetMappings;
        private List<FilterRequest> filters;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class PipelineTableResponse {
        private String id;
        private String sourceTable;
        private Integer executionOrder;
        private TableMappingType mappingType;
        private String sourceSchemaSql;
        private List<TargetTableMappingResponse> targetMappings;
        private List<FilterResponse> filters;
    }

    /* ---------- Target Table Mappings ---------- */

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class TargetTableMappingRequest {
        @NotBlank private String targetTable;
        private WriteMode writeMode;
        private List<ColumnMappingRequest> columnMappings;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class TargetTableMappingResponse {
        private String id;
        private String targetTable;
        private WriteMode writeMode;
        private List<ColumnMappingResponse> columnMappings;
    }

    /* ---------- Column Mappings ---------- */

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class ColumnMappingRequest {
        /** Null for target-only mappings (e.g., CURRENT_TIMESTAMP, DEFAULT_IF_NULL) */
        private String sourceColumn;
        private String sourceType;
        @NotBlank private String targetColumn;
        private String targetType;
        private Integer mappingOrder;
        private String defaultValue;
        private List<TransformationRequest> transformations;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class ColumnMappingResponse {
        private String id;
        private String sourceColumn;
        private String sourceType;
        private String targetColumn;
        private String targetType;
        private Integer mappingOrder;
        private String defaultValue;
        private List<TransformationResponse> transformations;
    }

    /* ---------- Transformations ---------- */

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class TransformationRequest {
        @NotNull private TransformFunction functionName;
        private String arguments;
        private Integer executionOrder;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class TransformationResponse {
        private String id;
        private TransformFunction functionName;
        private String arguments;
        private Integer executionOrder;
    }

    /* ---------- Filters ---------- */

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class FilterRequest {
        @NotBlank private String columnName;
        @NotNull  private FilterOperator operator;
        private String value;
        private LogicalOperator logicalOperator;
        private Integer filterOrder;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class FilterResponse {
        private String id;
        private String columnName;
        private FilterOperator operator;
        private String value;
        private LogicalOperator logicalOperator;
        private Integer filterOrder;
    }

    /* ---------- Pipeline Actions ---------- */

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class PipelineActionRequest {
        @NotNull private PipelineAction action;
    }

    public enum PipelineAction {
        START, PAUSE, RESUME, STOP, VALIDATE
    }

    /* ---------- Pipeline Export & Import ---------- */

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class PipelineExportDto {
        private Integer version;
        private PipelineConfigDto pipeline;
        private List<ConnectionConfigDto> connections;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class ConnectionConfigDto {
        private String name;
        private DatabaseType dbType;
        private String dbVersion;
        private String host;
        private Integer port;
        private String databaseName;
        private String schemaName;
        private String username;
        private String extraProperties;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class PipelineConfigDto {
        private String name;
        private String description;
        private String sourceConnectionName;
        private String targetConnectionName;
        private String sourceAdapterId;
        private String targetAdapterId;
        private String sourceConfig;
        private String targetConfig;
        private PipelineStatus status;
        private Integer chunkSize;
        private WriteMode defaultWriteMode;
        private Boolean ignoreExceptions;
        private Integer maxErrorThreshold;
        private Boolean logSourceRow;
        private Integer sourcePoolSize;
        private Integer targetPoolSize;
        private Boolean previewInflightRecords;
        private PipelineMode pipelineMode;
        private String cdcDirectoryPath;
        private String cdcFilePattern;
        private String cdcStartingScn;
        private String cdcLogType;
        private Integer cdcFlushIntervalMs;
        private Integer cdcBatchSize;
        private List<PipelineTableConfigDto> tables;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class PipelineTableConfigDto {
        private String sourceTable;
        private Integer executionOrder;
        private TableMappingType mappingType;
        private String sourceSchemaSql;
        private List<TargetTableMappingConfigDto> targetMappings;
        private List<FilterConfigDto> filters;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class TargetTableMappingConfigDto {
        private String targetTable;
        private WriteMode writeMode;
        private List<ColumnMappingConfigDto> columnMappings;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class ColumnMappingConfigDto {
        private String sourceColumn;
        private String sourceType;
        private String targetColumn;
        private String targetType;
        private Integer mappingOrder;
        private String defaultValue;
        private List<TransformationConfigDto> transformations;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class TransformationConfigDto {
        private TransformFunction functionName;
        private Object arguments;
        private Integer executionOrder;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class FilterConfigDto {
        private String columnName;
        private FilterOperator operator;
        private String value;
        private LogicalOperator logicalOperator;
        private Integer filterOrder;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class PipelineImportResultDto {
        private boolean success;
        private String pipelineId;
        private String pipelineName;
        private List<String> createdConnectionNames;
        private List<String> existingConnectionNames;
        private List<String> createdConnectionIds;
        private int tablesCount;
        private int columnMappingsCount;
        private int transformationsCount;
        private List<String> warnings;
        private List<String> errors;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class PipelineRollbackRequest {
        private String pipelineId;
        private List<String> createdConnectionIds;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class PipelineRollbackResultDto {
        private boolean success;
        private String message;
        private List<String> deletedConnectionIds;
        private String deletedPipelineId;
    }
}