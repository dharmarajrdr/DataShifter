package com.datashifter.pipeline.services.implementations;

import com.datashifter.common.dtos.WorkflowDtos.WorkflowResponse;
import com.datashifter.common.enums.Permissions;
import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.enums.WorkflowStatus;
import com.datashifter.common.models.*;
import com.datashifter.common.repositories.CommonWorkflowEdgeRepository;
import com.datashifter.common.repositories.CommonWorkflowNodeRepository;
import com.datashifter.common.repositories.CommonWorkflowRepository;
import com.datashifter.common.security.UserContext;
import com.datashifter.pipeline.repositories.PipelineRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class WorkflowCloneHelper {

    private final CommonWorkflowRepository workflowRepository;
    private final CommonWorkflowNodeRepository nodeRepository;
    private final CommonWorkflowEdgeRepository edgeRepository;
    private final PipelineRepository pipelineRepository;
    private final WorkflowCanvasHelper canvasHelper;
    private final WorkflowMapper workflowMapper;

    public WorkflowResponse cloneWorkflow(Workflow source) {
        UserContext.assertPermission(Permissions.WORKFLOW_CREATE);

        String cloneName = source.getName() + " (Copy)";
        int suffix = 2;
        while (workflowRepository.existsByOrgIdAndNameIgnoreCase(source.getOrgId(), cloneName)) {
            cloneName = source.getName() + " (Copy " + suffix++ + ")";
        }

        Workflow cloned = Workflow.builder()
                .orgId(source.getOrgId())
                .namespace(source.getNamespace())
                .name(cloneName)
                .description(source.getDescription())
                .status(WorkflowStatus.DRAFT)
                .createdBy(source.getCreatedBy())
                .build();
        cloned = workflowRepository.save(cloned);

        List<WorkflowNode> sourceNodes = nodeRepository.findByWorkflow_Id(source.getId());
        Map<String, Pipeline> sourcePipelines = canvasHelper.loadPipelinesMap(sourceNodes);
        Map<String, String> oldToNewPipelineId = new HashMap<>();

        for (WorkflowNode srcNode : sourceNodes) {
            Pipeline srcPipeline = sourcePipelines.get(srcNode.getPipelineId());
            if (srcPipeline == null) continue;

            Pipeline clonedPipeline = clonePipelineEntity(srcPipeline, cloned.getId());
            oldToNewPipelineId.put(srcPipeline.getId(), clonedPipeline.getId());

            WorkflowNode clonedNode = WorkflowNode.builder()
                    .workflow(cloned)
                    .pipelineId(clonedPipeline.getId())
                    .positionX(srcNode.getPositionX())
                    .positionY(srcNode.getPositionY())
                    .build();
            nodeRepository.save(clonedNode);
        }

        List<WorkflowEdge> sourceEdges = edgeRepository.findByWorkflow_Id(source.getId());
        for (WorkflowEdge srcEdge : sourceEdges) {
            String newSrcId = oldToNewPipelineId.get(srcEdge.getSourcePipelineId());
            String newTgtId = oldToNewPipelineId.get(srcEdge.getTargetPipelineId());
            if (newSrcId == null || newTgtId == null) continue;

            WorkflowEdge clonedEdge = WorkflowEdge.builder()
                    .workflow(cloned)
                    .sourcePipelineId(newSrcId)
                    .targetPipelineId(newTgtId)
                    .onFailureAction(srcEdge.getOnFailureAction())
                    .dataValidationEnabled(srcEdge.isDataValidationEnabled())
                    .onDataMismatchAction(srcEdge.getOnDataMismatchAction())
                    .dataValidationTestCases(srcEdge.getDataValidationTestCases())
                    .build();
            edgeRepository.save(clonedEdge);
        }

        nodeRepository.flush();
        edgeRepository.flush();
        return workflowMapper.toFullResponse(cloned);
    }

    public Pipeline clonePipelineEntity(Pipeline src, String targetWorkflowId) {
        Pipeline copy = Pipeline.builder()
                .namespace(src.getNamespace())
                .name(src.getName() + " (Copy)")
                .description(src.getDescription())
                .sourceConnectionId(src.getSourceConnectionId())
                .targetConnectionId(src.getTargetConnectionId())
                .sourceAdapterId(src.getSourceAdapterId())
                .targetAdapterId(src.getTargetAdapterId())
                .sourceConfig(src.getSourceConfig())
                .targetConfig(src.getTargetConfig())
                .status(src.getStatus() == PipelineStatus.VALIDATED ? PipelineStatus.VALIDATED : PipelineStatus.DRAFT)
                .chunkSize(src.getChunkSize())
                .defaultWriteMode(src.getDefaultWriteMode())
                .ignoreExceptions(src.getIgnoreExceptions())
                .maxErrorThreshold(src.getMaxErrorThreshold())
                .logSourceRow(src.getLogSourceRow())
                .sourcePoolSize(src.getSourcePoolSize())
                .targetPoolSize(src.getTargetPoolSize())
                .previewInflightRecords(src.getPreviewInflightRecords())
                .clearLogsOnStart(src.getClearLogsOnStart())
                .pipelineMode(src.getPipelineMode())
                .cdcLogType(src.getCdcLogType())
                .cdcDirectoryPath(src.getCdcDirectoryPath())
                .cdcFilePattern(src.getCdcFilePattern())
                .cdcStartingScn(src.getCdcStartingScn())
                .cdcFlushIntervalMs(src.getCdcFlushIntervalMs())
                .cdcBatchSize(src.getCdcBatchSize())
                .createdBy(src.getCreatedBy())
                .build();

        if (src.getPipelineTables() != null) {
            for (PipelineTable srcPt : src.getPipelineTables()) {
                PipelineTable copyPt = PipelineTable.builder()
                        .pipeline(copy)
                        .sourceTable(srcPt.getSourceTable())
                        .executionOrder(srcPt.getExecutionOrder())
                        .mappingType(srcPt.getMappingType())
                        .sourceSchemaSql(srcPt.getSourceSchemaSql())
                        .build();

                if (srcPt.getTargetTableMappings() != null) {
                    for (TargetTableMapping srcTtm : srcPt.getTargetTableMappings()) {
                        TargetTableMapping copyTtm = TargetTableMapping.builder()
                                .pipelineTable(copyPt)
                                .targetTable(srcTtm.getTargetTable())
                                .writeMode(srcTtm.getWriteMode())
                                .build();

                        if (srcTtm.getColumnMappings() != null) {
                            for (ColumnMapping srcCm : srcTtm.getColumnMappings()) {
                                ColumnMapping copyCm = ColumnMapping.builder()
                                        .targetTableMapping(copyTtm)
                                        .sourceColumn(srcCm.getSourceColumn())
                                        .sourceType(srcCm.getSourceType())
                                        .targetColumn(srcCm.getTargetColumn())
                                        .targetType(srcCm.getTargetType())
                                        .mappingOrder(srcCm.getMappingOrder())
                                        .defaultValue(srcCm.getDefaultValue())
                                        .build();

                                if (srcCm.getTransformations() != null) {
                                    for (var srcTx : srcCm.getTransformations()) {
                                        copyCm.getTransformations().add(Transformation.builder()
                                                .columnMapping(copyCm)
                                                .functionName(srcTx.getFunctionName())
                                                .arguments(srcTx.getArguments())
                                                .executionOrder(srcTx.getExecutionOrder())
                                                .build());
                                    }
                                }
                                copyTtm.getColumnMappings().add(copyCm);
                            }
                        }
                        copyPt.getTargetTableMappings().add(copyTtm);
                    }
                }

                if (srcPt.getFilters() != null) {
                    for (var srcF : srcPt.getFilters()) {
                        copyPt.getFilters().add(Filter.builder()
                                .pipelineTable(copyPt)
                                .columnName(srcF.getColumnName())
                                .operator(srcF.getOperator())
                                .value(srcF.getValue())
                                .logicalOperator(srcF.getLogicalOperator())
                                .filterOrder(srcF.getFilterOrder())
                                .build());
                    }
                }
                copy.getPipelineTables().add(copyPt);
            }
        }
        return pipelineRepository.save(copy);
    }
}
