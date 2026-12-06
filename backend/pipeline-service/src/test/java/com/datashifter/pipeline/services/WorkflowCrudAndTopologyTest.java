package com.datashifter.pipeline.services;

import com.datashifter.common.dtos.PipelineDtos.*;
import com.datashifter.common.dtos.WorkflowDtos.*;
import com.datashifter.common.enums.*;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.models.Workflow;
import com.datashifter.common.models.WorkflowNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class WorkflowCrudAndTopologyTest extends WorkflowServiceTestBase {

    @Test
    @DisplayName("Phase 2: Rejects importing a pipeline that is not in VALIDATED status")
    void rejectUnvalidatedPipelineImport() {
        Workflow wf = buildWorkflow("wf-1", "Order Migration", WorkflowStatus.DRAFT);
        Pipeline draftPipeline = buildPipeline("p-draft", "Draft Pipeline", PipelineStatus.DRAFT);

        when(workflowRepository.findByIdAndOrgId("wf-1", orgId)).thenReturn(Optional.of(wf));
        when(nodeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of());
        when(pipelineRepository.findById("p-draft")).thenReturn(Optional.of(draftPipeline));
        when(nodeRepository.findByPipelineIdWithWorkflow("p-draft")).thenReturn(Optional.empty());

        AddWorkflowPipelinesRequest req = AddWorkflowPipelinesRequest.builder()
                .pipelineIds(List.of("p-draft"))
                .build();

        DatashifterException ex = assertThrows(DatashifterException.class,
                () -> workflowService.addPipelines("wf-1", req));
        assertTrue(ex.getMessage().contains("must be in VALIDATED status"));
    }

    @Test
    @DisplayName("Phase 2: Rejects importing a pipeline that already belongs to another workflow (0-or-1 membership)")
    void rejectPipelineAlreadyInAnotherWorkflow() {
        Workflow wf1 = buildWorkflow("wf-1", "Workflow One", WorkflowStatus.DRAFT);
        Workflow wf2 = buildWorkflow("wf-2", "Workflow Two", WorkflowStatus.READY);
        Pipeline p1 = buildPipeline("p-1", "Shared Pipeline", PipelineStatus.VALIDATED);
        WorkflowNode existingNode = WorkflowNode.builder()
                .workflow(wf2)
                .pipelineId("p-1")
                .build();

        when(workflowRepository.findByIdAndOrgId("wf-1", orgId)).thenReturn(Optional.of(wf1));
        when(nodeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of());
        when(pipelineRepository.findById("p-1")).thenReturn(Optional.of(p1));
        when(nodeRepository.findByPipelineIdWithWorkflow("p-1")).thenReturn(Optional.of(existingNode));

        AddWorkflowPipelinesRequest req = AddWorkflowPipelinesRequest.builder()
                .pipelineIds(List.of("p-1"))
                .build();

        DatashifterException ex = assertThrows(DatashifterException.class,
                () -> workflowService.addPipelines("wf-1", req));
        assertTrue(ex.getMessage().contains("already belongs to workflow 'Workflow Two'"));
    }

    @Test
    @DisplayName("Phase 2: Allows parallel fan-out and fan-in DAG connections while rejecting circular links")
    void allowParallelDagAndRejectCircularLinks() {
        Workflow wf = buildWorkflow("wf-1", "Parallel DAG Workflow", WorkflowStatus.DRAFT);
        Pipeline p1 = buildPipeline("p-1", "Step 1", PipelineStatus.VALIDATED);
        Pipeline p2 = buildPipeline("p-2", "Step 2A", PipelineStatus.VALIDATED);
        Pipeline p3 = buildPipeline("p-3", "Step 2B", PipelineStatus.VALIDATED);
        Pipeline p4 = buildPipeline("p-4", "Step 3 Join", PipelineStatus.VALIDATED);

        when(workflowRepository.findByIdAndOrgId("wf-1", orgId)).thenReturn(Optional.of(wf));
        lenient().when(nodeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of());
        lenient().when(edgeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of());
        lenient().when(pipelineRepository.findById("p-1")).thenReturn(Optional.of(p1));
        lenient().when(pipelineRepository.findById("p-2")).thenReturn(Optional.of(p2));
        lenient().when(pipelineRepository.findById("p-3")).thenReturn(Optional.of(p3));
        lenient().when(pipelineRepository.findById("p-4")).thenReturn(Optional.of(p4));
        lenient().when(nodeRepository.findByPipelineIdWithWorkflow(anyString())).thenReturn(Optional.empty());

        List<WorkflowNodeInput> nodes = List.of(
                WorkflowNodeInput.builder().pipelineId("p-1").positionX(260.0).positionY(80.0).build(),
                WorkflowNodeInput.builder().pipelineId("p-2").positionX(100.0).positionY(220.0).build(),
                WorkflowNodeInput.builder().pipelineId("p-3").positionX(420.0).positionY(220.0).build(),
                WorkflowNodeInput.builder().pipelineId("p-4").positionX(260.0).positionY(360.0).build()
        );

        // 1. Parallel Fan-out (p-1 -> p-2, p-1 -> p-3) and Fan-in Join (p-2 -> p-4, p-3 -> p-4) is allowed
        SaveWorkflowCanvasRequest parallelDagReq = SaveWorkflowCanvasRequest.builder()
                .nodes(nodes)
                .edges(List.of(
                        WorkflowEdgeInput.builder().sourcePipelineId("p-1").targetPipelineId("p-2").build(),
                        WorkflowEdgeInput.builder().sourcePipelineId("p-1").targetPipelineId("p-3").build(),
                        WorkflowEdgeInput.builder().sourcePipelineId("p-2").targetPipelineId("p-4").build(),
                        WorkflowEdgeInput.builder().sourcePipelineId("p-3").targetPipelineId("p-4").build()
                ))
                .build();

        assertDoesNotThrow(() -> workflowService.saveCanvas("wf-1", parallelDagReq));

        // 2. Cycle violation: p-1 -> p-2 -> p-1
        SaveWorkflowCanvasRequest cycleReq = SaveWorkflowCanvasRequest.builder()
                .nodes(nodes.subList(0, 2))
                .edges(List.of(
                        WorkflowEdgeInput.builder().sourcePipelineId("p-1").targetPipelineId("p-2").build(),
                        WorkflowEdgeInput.builder().sourcePipelineId("p-2").targetPipelineId("p-1").build()
                ))
                .build();

        DatashifterException cycleEx = assertThrows(DatashifterException.class,
                () -> workflowService.saveCanvas("wf-1", cycleReq));
        assertTrue(cycleEx.getMessage().contains("Circular pipeline links are not allowed"));
    }

    @Test
    @DisplayName("Phase 2: Blocks deleting or standalone running a pipeline that belongs to a workflow")
    void blockDeleteAndStandaloneRunWhenLockedToWorkflow() {
        Workflow wf = buildWorkflow("wf-1", "Parent Workflow", WorkflowStatus.READY);
        Pipeline p1 = buildPipeline("p-1", "Locked Pipeline", PipelineStatus.VALIDATED);
        WorkflowNode node = WorkflowNode.builder().workflow(wf).pipelineId("p-1").build();

        when(pipelineRepository.findById("p-1")).thenReturn(Optional.of(p1));
        when(nodeRepository.findByPipelineIdWithWorkflow("p-1")).thenReturn(Optional.of(node));

        // 1. Block delete
        DatashifterException deleteEx = assertThrows(DatashifterException.class,
                () -> pipelineService.delete("p-1"));
        assertTrue(deleteEx.getMessage().contains("linked to workflow 'Parent Workflow'"));

        // 2. Block standalone START
        PipelineActionRequest startReq = new PipelineActionRequest();
        startReq.setAction(PipelineAction.START);
        DatashifterException startEx = assertThrows(DatashifterException.class,
                () -> pipelineService.performAction("p-1", startReq));
        assertTrue(startEx.getMessage().contains("locked to workflow 'Parent Workflow'"));
    }

    @Test
    @DisplayName("Phase 3: Blocks starting a workflow when there are multiple disconnected chains")
    void blockStartWhenMultipleChainsExist() {
        Workflow wf = buildWorkflow("wf-1", "Multi Chain Workflow", WorkflowStatus.DRAFT);
        Pipeline p1 = buildPipeline("p-1", "Pipeline 1", PipelineStatus.VALIDATED);
        Pipeline p2 = buildPipeline("p-2", "Pipeline 2", PipelineStatus.VALIDATED);
        WorkflowNode n1 = WorkflowNode.builder().workflow(wf).pipelineId("p-1").positionY(80.0).build();
        WorkflowNode n2 = WorkflowNode.builder().workflow(wf).pipelineId("p-2").positionY(220.0).build();

        when(workflowRepository.findByIdAndOrgId("wf-1", orgId)).thenReturn(Optional.of(wf));
        when(nodeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of(n1, n2));
        when(edgeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of()); // 0 edges -> 2 disconnected chains
        when(pipelineRepository.findAllById(anyList())).thenReturn(List.of(p1, p2));

        WorkflowActionRequest startReq = WorkflowActionRequest.builder()
                .action(WorkflowAction.START)
                .build();

        DatashifterException ex = assertThrows(DatashifterException.class,
                () -> workflowService.performAction("wf-1", startReq));
        assertTrue(ex.getMessage().contains("only one connected chain of pipelines (currently 2 chains)"));
    }

    @Test
    @DisplayName("Bulk validates unvalidated pipelines in a workflow")
    void testValidatePipelines() {
        Workflow workflow = buildWorkflow("wf-1", "ETL Workflow", WorkflowStatus.DRAFT);
        when(workflowRepository.findByIdAndOrgId("wf-1", orgId)).thenReturn(Optional.of(workflow));

        Pipeline p1 = buildPipeline("p-1", "Pipe 1", PipelineStatus.NOT_VALIDATED);
        Pipeline p2 = buildPipeline("p-2", "Pipe 2", PipelineStatus.VALIDATED);

        WorkflowNode n1 = WorkflowNode.builder().workflow(workflow).pipelineId("p-1").positionX(0.0).positionY(0.0).build();
        n1.setId("n-1");
        WorkflowNode n2 = WorkflowNode.builder().workflow(workflow).pipelineId("p-2").positionX(100.0).positionY(0.0).build();
        n2.setId("n-2");

        when(nodeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of(n1, n2));
        when(pipelineRepository.findAllById(List.of("p-1", "p-2"))).thenReturn(List.of(p1, p2));
        when(mappingService.validatePipeline(p1)).thenReturn(Collections.emptyList());
        when(workflowRepository.save(any(Workflow.class))).thenAnswer(invocation -> invocation.getArgument(0));

        WorkflowResponse res = workflowService.validatePipelines("wf-1");

        assertNotNull(res);
        assertEquals(PipelineStatus.VALIDATED, p1.getStatus());
        verify(pipelineRepository).save(p1);
    }

    @Test
    @DisplayName("Bulk validate sets status to INVALID and preserves error detail when validation fails")
    void testValidatePipelinesWithFailure() throws Exception {
        Workflow workflow = buildWorkflow("wf-2", "Failing ETL Workflow", WorkflowStatus.DRAFT);
        when(workflowRepository.findByIdAndOrgId("wf-2", orgId)).thenReturn(Optional.of(workflow));

        Pipeline p1 = buildPipeline("p-1", "Pipe 1", PipelineStatus.NOT_VALIDATED);
        WorkflowNode n1 = WorkflowNode.builder().workflow(workflow).pipelineId("p-1").positionX(0.0).positionY(0.0).build();
        n1.setId("n-1");

        when(nodeRepository.findByWorkflow_Id("wf-2")).thenReturn(List.of(n1));
        when(pipelineRepository.findAllById(List.of("p-1"))).thenReturn(List.of(p1));
        when(mappingService.validatePipeline(p1)).thenReturn(List.of("Missing NOT NULL mapping"));
        when(objectMapper.writeValueAsString(any())).thenReturn("[\"Missing NOT NULL mapping\"]");
        when(objectMapper.readValue(eq("[\"Missing NOT NULL mapping\"]"), any(com.fasterxml.jackson.core.type.TypeReference.class)))
                .thenReturn(List.of("Missing NOT NULL mapping"));
        when(workflowRepository.save(any(Workflow.class))).thenAnswer(invocation -> invocation.getArgument(0));

        WorkflowResponse res = workflowService.validatePipelines("wf-2");

        assertNotNull(res);
        assertEquals(PipelineStatus.INVALID, p1.getStatus());
        assertEquals(PipelineStatus.INVALID, res.getNodes().get(0).getPipelineStatus());
        assertNotNull(res.getNodes().get(0).getValidationErrors());
        assertTrue(res.getNodes().get(0).getValidationErrors().contains("Missing NOT NULL mapping"));
    }
}
