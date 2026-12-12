package com.datashifter.common.dtos;

import com.datashifter.common.enums.DataValidationMismatchAction;
import com.datashifter.common.enums.PipelineMode;
import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.enums.WorkflowFailureAction;
import com.datashifter.common.enums.WorkflowStatus;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.time.Instant;
import java.util.List;

public class WorkflowDtos {
    private WorkflowDtos() {}

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class CreateWorkflowRequest {
        @NotBlank private String name;
        private String description;
        private String namespaceId;
        private List<WorkflowNodeInput> nodes;
        private List<WorkflowEdgeInput> edges;
        private List<String> approverUserIds;
        private List<String> runnerUserIds;
        private List<String> editorUserIds;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class UpdateWorkflowRequest {
        private String name;
        private String description;
        private String namespaceId;
        private List<WorkflowNodeInput> nodes;
        private List<WorkflowEdgeInput> edges;
        private List<String> approverUserIds;
        private List<String> runnerUserIds;
        private List<String> editorUserIds;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class SaveWorkflowCanvasRequest {
        private List<WorkflowNodeInput> nodes;
        private List<WorkflowEdgeInput> edges;
        private List<String> approverUserIds;
        private List<String> runnerUserIds;
        private List<String> editorUserIds;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class AddWorkflowPipelinesRequest {
        private List<String> pipelineIds;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class WorkflowNodeInput {
        @NotBlank private String pipelineId;
        private Double positionX;
        private Double positionY;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class DataValidationTestCaseDto {
        private String id;
        private String title;
        private String sourceTable;
        private String sourceWhere;
        private String targetTable;
        private String targetWhere;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class DataValidationResultDto {
        private String testCaseId;
        private String title;
        private String sourceTable;
        private String targetTable;
        private Long sourceCount;
        private Long targetCount;
        private boolean passed;
        private String errorMessage;
        private String executedAt;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class WorkflowEdgeInput {
        @NotBlank private String sourcePipelineId;
        @NotBlank private String targetPipelineId;
        private WorkflowFailureAction onFailureAction;
        private Boolean dataValidationEnabled;
        private DataValidationMismatchAction onDataMismatchAction;
        private List<DataValidationTestCaseDto> dataValidationTestCases;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class WorkflowNodeResponse {
        private String id;
        private String pipelineId;
        private String pipelineName;
        private String pipelineCreatedBy;
        private String sourceName;
        private String targetName;
        private int tableCount;
        private PipelineStatus pipelineStatus;
        private Double positionX;
        private Double positionY;
        private double progress;
        private long rowsProcessed;
        private long totalRows;
        private long rowsPerSec;
        private long errorsSkipped;
        private String eta;
        private PipelineMode pipelineMode;
        private List<String> validationErrors;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class WorkflowEdgeResponse {
        private String id;
        private String sourcePipelineId;
        private String targetPipelineId;
        private WorkflowFailureAction onFailureAction;
        private boolean dataValidationEnabled;
        private DataValidationMismatchAction onDataMismatchAction;
        private List<DataValidationTestCaseDto> dataValidationTestCases;
        private String dataValidationStatus;
        private List<DataValidationResultDto> dataValidationResults;
        private String dataValidationResolvedBy;
        private String dataValidationResolvedAt;
        private String dataValidationRequestedAt;
    }

    public enum WorkflowAction {
        START, PAUSE, RESUME, STOP, RERUN_FAILED_STAGE, RERUN_FROM_CHECKPOINT, VALIDATE_PIPELINES
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class WorkflowActionRequest {
        private WorkflowAction action;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class WorkflowResponse {
        private String id;
        private String orgId;
        private String namespaceId;
        private String namespaceName;
        private String name;
        private String description;
        private WorkflowStatus status;
        private String currentPipelineId;
        private boolean singleChainReady;
        private int chainCount;
        private double overallProgress;
        private long totalRowsProcessed;
        private long totalErrorsSkipped;
        private List<String> validationErrors;
        private List<WorkflowNodeResponse> nodes;
        private List<WorkflowEdgeResponse> edges;
        private String ownerName;
        private String creatorId;
        private List<String> approverUserIds;
        private List<String> runnerUserIds;
        private List<String> editorUserIds;
        private String ownerInitials;
        private String ownerColor;
        private Instant createdAt;
        private Instant updatedAt;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class WorkflowSummaryResponse {
        private String id;
        private String name;
        private String description;
        private String namespaceId;
        private String namespaceName;
        private WorkflowStatus status;
        private int pipelineCount;
        private int chainCount;
        private boolean singleChainReady;
        private List<String> orderedPipelineNames;
        private double progress;
        private String ownerName;
        private String creatorId;
        private List<String> approverUserIds;
        private List<String> runnerUserIds;
        private List<String> editorUserIds;
        private String ownerInitials;
        private String ownerColor;
        private Instant createdAt;
        private Instant updatedAt;
    }
}
