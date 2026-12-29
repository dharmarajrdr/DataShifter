package com.datashifter.common.models;

import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.enums.WriteMode;
import jakarta.persistence.*;
import lombok.*;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "pipelines")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Pipeline extends BaseEntity {

    @Column(nullable = false)
    private String name;

    @Lob
    @Column
    private String description;

    /** Namespace for grouping. Null or empty → assigned to 'Default' namespace */
    @ManyToOne
    private Namespace namespace;

    /** Pipeline creator/owner — populated from auth context in Phase 2 */
    @ManyToOne
    @JoinColumn(name = "created_by")
    private AppUser createdBy;

    @Column(name = "source_connection_id", length = 36)
    private String sourceConnectionId;

    @Column(name = "target_connection_id", length = 36)
    private String targetConnectionId;

    @Column(name = "source_adapter_id", length = 36)
    private String sourceAdapterId;

    @Column(name = "target_adapter_id", length = 36)
    private String targetAdapterId;

    @Column(name = "source_config", columnDefinition = "TEXT")
    private String sourceConfig;

    @Column(name = "target_config", columnDefinition = "TEXT")
    private String targetConfig;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private PipelineStatus status = PipelineStatus.NOT_VALIDATED;

    @Column(name = "validation_errors", columnDefinition = "TEXT")
    private String validationErrors;

    @Column(name = "chunk_size", nullable = false)
    @Builder.Default
    private Integer chunkSize = 10000;

    @Enumerated(EnumType.STRING)
    @Column(name = "default_write_mode", nullable = false, length = 20)
    @Builder.Default
    private WriteMode defaultWriteMode = WriteMode.UPSERT;

    @Column(name = "ignore_exceptions", nullable = false)
    @Builder.Default
    private Boolean ignoreExceptions = false;

    @Column(name = "max_error_threshold", nullable = false)
    @Builder.Default
    private Integer maxErrorThreshold = 1000;

    @Column(name = "log_source_row", nullable = false)
    @Builder.Default
    private Boolean logSourceRow = true;

    /** Number of parallel worker threads. 0 or null = use system default. */
    @Column(name = "parallel_workers")
    @Builder.Default
    private Integer parallelWorkers = 0;

    @Column(name = "source_pool_size")
    @Builder.Default
    private Integer sourcePoolSize = 5;

    @Column(name = "target_pool_size")
    @Builder.Default
    private Integer targetPoolSize = 10;

    @Column(name = "preview_inflight_records")
    @Builder.Default
    private Boolean previewInflightRecords = true;

    @Column(name = "deployment_group_id", length = 36)
    private String deploymentGroupId;

    @Column(name = "last_deployment_group_id", length = 36)
    private String lastDeploymentGroupId;

    @Column(name = "assigned_node_id", length = 36)
    private String assignedNodeId;

    @Column(name = "clear_logs_on_start")
    @Builder.Default
    private Boolean clearLogsOnStart = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "pipeline_mode", length = 20)
    @Builder.Default
    private com.datashifter.common.enums.PipelineMode pipelineMode = com.datashifter.common.enums.PipelineMode.BATCH;

    @Column(name = "cdc_directory_path")
    private String cdcDirectoryPath;

    @Column(name = "cdc_file_pattern", length = 255)
    private String cdcFilePattern;

    @Column(name = "filter_transaction_boundary")
    @Builder.Default
    private Boolean filterTransactionBoundary = false;

    @Column(name = "preserve_transaction_boundary")
    @Builder.Default
    private Boolean preserveTransactionBoundary = false;

    @Column(name = "cdc_starting_scn", length = 50)
    private String cdcStartingScn;

    @Column(name = "cdc_log_type", length = 50)
    @Builder.Default
    private String cdcLogType = "ORACLE_TRAIL";

    @Column(name = "cdc_flush_interval_ms")
    @Builder.Default
    private Integer cdcFlushIntervalMs = 200;

    @Column(name = "cdc_batch_size")
    @Builder.Default
    private Integer cdcBatchSize = 500;

    @Column(name = "dlq_enabled", nullable = false)
    @Builder.Default
    private Boolean dlqEnabled = false;

    @Column(name = "dlq_ttl_hours", nullable = false)
    @Builder.Default
    private Integer dlqTtlHours = 168;

    @Column(name = "clear_dlq_on_start", nullable = false)
    @Builder.Default
    private Boolean clearDlqOnStart = false;

    @Column(name = "dlq_webhook_channel_id", length = 36)
    private String dlqWebhookChannelId;

    @OneToMany(mappedBy = "pipeline", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("executionOrder ASC")
    @Builder.Default
    private Set<PipelineTable> pipelineTables = new LinkedHashSet<>();
}