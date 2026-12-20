package com.datashifter.pipeline.services.interfaces;

import com.datashifter.common.dtos.PipelineDtos.PipelineSummaryResponse;
import com.datashifter.common.dtos.WorkflowDtos.*;

import java.util.List;

public interface WorkflowService {

    WorkflowResponse create(CreateWorkflowRequest request);

    WorkflowResponse update(String id, UpdateWorkflowRequest request);

    WorkflowResponse saveCanvas(String id, SaveWorkflowCanvasRequest request);

    WorkflowResponse addPipelines(String id, AddWorkflowPipelinesRequest request);

    WorkflowResponse removePipeline(String id, String pipelineId);

    WorkflowResponse getById(String id);

    List<WorkflowSummaryResponse> getAll();

    List<PipelineSummaryResponse> getEligiblePipelines(String workflowId);

    void delete(String id);
    void delete(String id, boolean deletePipelines);

    WorkflowResponse performAction(String id, WorkflowActionRequest action);

    WorkflowResponse validatePipelines(String id);

    WorkflowResponse cloneWorkflow(String id);

    WorkflowResponse resolveEdgeDataValidation(String workflowId, String edgeId, boolean approve);

    void syncWorkflowStatusForPipeline(String pipelineId);

    WorkflowResponse deploy(String id, String deploymentGroupId);

    WorkflowResponse undeploy(String id);
}

