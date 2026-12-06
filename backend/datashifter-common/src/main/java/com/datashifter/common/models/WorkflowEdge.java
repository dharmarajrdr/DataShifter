package com.datashifter.common.models;

import com.datashifter.common.enums.DataValidationMismatchAction;
import com.datashifter.common.enums.WorkflowFailureAction;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "workflow_edges", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"workflow_id", "source_pipeline_id", "target_pipeline_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WorkflowEdge extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "workflow_id", nullable = false)
    private Workflow workflow;

    @Column(name = "source_pipeline_id", nullable = false, length = 36)
    private String sourcePipelineId;

    @Column(name = "target_pipeline_id", nullable = false, length = 36)
    private String targetPipelineId;

    @Enumerated(EnumType.STRING)
    @Column(name = "on_failure_action", nullable = false, length = 32)
    @Builder.Default
    private WorkflowFailureAction onFailureAction = WorkflowFailureAction.STOP_WORKFLOW;

    @Column(name = "data_validation_enabled", nullable = false)
    @Builder.Default
    private boolean dataValidationEnabled = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "on_data_mismatch_action", nullable = false, length = 32)
    @Builder.Default
    private DataValidationMismatchAction onDataMismatchAction = DataValidationMismatchAction.FAIL_WORKFLOW;

    @Column(name = "data_validation_test_cases", columnDefinition = "TEXT")
    private String dataValidationTestCases;

    @Column(name = "data_validation_status", length = 32)
    private String dataValidationStatus;

    @Column(name = "data_validation_results", columnDefinition = "TEXT")
    private String dataValidationResults;

    @Column(name = "data_validation_resolved_by", length = 200)
    private String dataValidationResolvedBy;

    @Column(name = "data_validation_resolved_at", length = 64)
    private String dataValidationResolvedAt;

    @Column(name = "data_validation_requested_at", length = 64)
    private String dataValidationRequestedAt;
}
