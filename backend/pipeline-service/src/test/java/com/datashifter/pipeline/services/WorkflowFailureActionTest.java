package com.datashifter.pipeline.services;

import com.datashifter.common.dtos.WorkflowDtos.WorkflowAction;
import com.datashifter.common.dtos.WorkflowDtos.WorkflowActionRequest;
import com.datashifter.common.enums.*;
import com.datashifter.common.events.KafkaTopics;
import com.datashifter.common.events.PipelineEvents.PipelineJobEvent;
import com.datashifter.common.events.PipelineEvents.StatusChangeEvent;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.models.Workflow;
import com.datashifter.common.models.WorkflowEdge;
import com.datashifter.common.models.WorkflowNode;
import jakarta.persistence.Query;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class WorkflowFailureActionTest extends WorkflowServiceTestBase {

    @Test
    @DisplayName("Phase 3: Evaluates STOP_WORKFLOW, STOP_PIPELINE, and CONTINUE_PIPELINE on predecessor failure")
    void evaluateFailureActionsOnPredecessorError() {
        Workflow wf = buildWorkflow("wf-1", "Failure Action Workflow", WorkflowStatus.RUNNING);
        Pipeline p1 = buildPipeline("p-1", "Step 1", PipelineStatus.RUNNING);
        Pipeline p2 = buildPipeline("p-2", "Step 2", PipelineStatus.VALIDATED);
        Pipeline p3 = buildPipeline("p-3", "Step 3", PipelineStatus.VALIDATED);

        WorkflowNode n1 = WorkflowNode.builder().workflow(wf).pipelineId("p-1").build();
        WorkflowNode n2 = WorkflowNode.builder().workflow(wf).pipelineId("p-2").build();
        WorkflowNode n3 = WorkflowNode.builder().workflow(wf).pipelineId("p-3").build();

        WorkflowEdge e12 = WorkflowEdge.builder()
                .workflow(wf)
                .sourcePipelineId("p-1")
                .targetPipelineId("p-2")
                .onFailureAction(WorkflowFailureAction.STOP_PIPELINE)
                .build();
        WorkflowEdge e23 = WorkflowEdge.builder()
                .workflow(wf)
                .sourcePipelineId("p-2")
                .targetPipelineId("p-3")
                .onFailureAction(WorkflowFailureAction.STOP_WORKFLOW)
                .build();

        when(nodeRepository.findByPipelineIdWithWorkflow("p-1")).thenReturn(Optional.of(n1));
        when(nodeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of(n1, n2, n3));
        when(edgeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of(e12, e23));
        lenient().when(edgeRepository.findByWorkflow_IdAndSourcePipelineId("wf-1", "p-1")).thenReturn(List.of(e12));
        lenient().when(edgeRepository.findByWorkflow_IdAndSourcePipelineId("wf-1", "p-2")).thenReturn(List.of(e23));
        when(pipelineRepository.findById("p-1")).thenReturn(Optional.of(p1));
        lenient().when(pipelineRepository.findById("p-2")).thenReturn(Optional.of(p2));
        lenient().when(pipelineRepository.findById("p-3")).thenReturn(Optional.of(p3));
        when(pipelineRepository.findAllById(anyList())).thenReturn(List.of(p1, p2, p3));

        // Case A: STOP_PIPELINE on p-1 -> p-2 stops p-2 and advances to p-3
        wf.setCurrentPipelineId("p-1");
        workflowService.handlePipelineStatusChange(StatusChangeEvent.builder()
                .pipelineId("p-1")
                .newStatus(PipelineStatus.ERRORED)
                .timestamp(Instant.now())
                .build());

        assertEquals(PipelineStatus.ERRORED, p1.getStatus());
        assertEquals(PipelineStatus.ERRORED, p2.getStatus());
        assertEquals(PipelineStatus.RUNNING, p3.getStatus());
        assertEquals("p-3", wf.getCurrentPipelineId());

        // Case B: CONTINUE_PIPELINE on p-1 -> p-2 starts p-2 directly
        wf.setStatus(WorkflowStatus.RUNNING);
        wf.setCurrentPipelineId("p-1");
        e12.setOnFailureAction(WorkflowFailureAction.CONTINUE_PIPELINE);
        p2.setStatus(PipelineStatus.VALIDATED);
        p3.setStatus(PipelineStatus.VALIDATED);

        workflowService.handlePipelineStatusChange(StatusChangeEvent.builder()
                .pipelineId("p-1")
                .newStatus(PipelineStatus.ERRORED)
                .timestamp(Instant.now())
                .build());

        assertEquals(PipelineStatus.RUNNING, p2.getStatus());
        assertEquals("p-2", wf.getCurrentPipelineId());

        // Case C: STOP_WORKFLOW on p-1 -> p-2 halts entire workflow
        wf.setStatus(WorkflowStatus.RUNNING);
        wf.setCurrentPipelineId("p-1");
        e12.setOnFailureAction(WorkflowFailureAction.STOP_WORKFLOW);
        p2.setStatus(PipelineStatus.VALIDATED);
        p3.setStatus(PipelineStatus.VALIDATED);

        workflowService.handlePipelineStatusChange(StatusChangeEvent.builder()
                .pipelineId("p-1")
                .newStatus(PipelineStatus.ERRORED)
                .timestamp(Instant.now())
                .build());

        assertEquals(WorkflowStatus.FAILED, wf.getStatus());
        assertNull(wf.getCurrentPipelineId());
        assertEquals(PipelineStatus.VALIDATED, p2.getStatus());
        assertEquals(PipelineStatus.VALIDATED, p3.getStatus());
    }

    @Test
    @DisplayName("Phase 4: RERUN_FAILED_STAGE preserves COMPLETED stages and restarts the failed stage from scratch")
    void rerunFailedStagePreservesCompletedAndRestartsFailedStage() {
        Workflow wf = buildWorkflow("wf-1", "Rerun Failed Stage Workflow", WorkflowStatus.FAILED);
        Pipeline p1 = buildPipeline("p-1", "Stage 1", PipelineStatus.COMPLETED);
        Pipeline p2 = buildPipeline("p-2", "Stage 2", PipelineStatus.ERRORED);
        Pipeline p3 = buildPipeline("p-3", "Stage 3", PipelineStatus.VALIDATED);

        WorkflowNode n1 = WorkflowNode.builder().workflow(wf).pipelineId("p-1").positionY(80.0).build();
        WorkflowNode n2 = WorkflowNode.builder().workflow(wf).pipelineId("p-2").positionY(220.0).build();
        WorkflowNode n3 = WorkflowNode.builder().workflow(wf).pipelineId("p-3").positionY(360.0).build();

        WorkflowEdge e12 = WorkflowEdge.builder().workflow(wf).sourcePipelineId("p-1").targetPipelineId("p-2").build();
        WorkflowEdge e23 = WorkflowEdge.builder().workflow(wf).sourcePipelineId("p-2").targetPipelineId("p-3").build();

        Query mockQuery = mock(Query.class);
        when(entityManager.createQuery(anyString())).thenReturn(mockQuery);
        when(mockQuery.setParameter(anyString(), any())).thenReturn(mockQuery);

        when(workflowRepository.findByIdAndOrgId("wf-1", orgId)).thenReturn(Optional.of(wf));
        when(nodeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of(n1, n2, n3));
        when(edgeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of(e12, e23));
        when(pipelineRepository.findAllById(anyList())).thenReturn(List.of(p1, p2, p3));
        when(pipelineRepository.findByOrgId(orgId)).thenReturn(List.of(p1, p2, p3));

        workflowService.performAction("wf-1", WorkflowActionRequest.builder()
                .action(WorkflowAction.RERUN_FAILED_STAGE)
                .build());

        assertEquals(WorkflowStatus.RUNNING, wf.getStatus());
        assertEquals("p-2", wf.getCurrentPipelineId());
        assertEquals(PipelineStatus.COMPLETED, p1.getStatus(), "Completed stage p-1 must remain COMPLETED");
        assertEquals(PipelineStatus.RUNNING, p2.getStatus(), "Failed stage p-2 must transition to RUNNING");
        assertEquals(PipelineStatus.VALIDATED, p3.getStatus(), "Downstream stage p-3 must be VALIDATED");

        ArgumentCaptor<PipelineJobEvent> jobCaptor = ArgumentCaptor.forClass(PipelineJobEvent.class);
        verify(kafkaTemplate).send(eq(KafkaTopics.PIPELINE_JOBS), jobCaptor.capture());
        assertEquals("p-2", jobCaptor.getValue().getPipelineId());
        assertEquals("START", jobCaptor.getValue().getAction());
    }

    @Test
    @DisplayName("Phase 4: RERUN_FROM_CHECKPOINT preserves COMPLETED stages and dispatches RETRY on the failed stage")
    void rerunFromCheckpointDispatchesRetryOnFailedStage() {
        Workflow wf = buildWorkflow("wf-1", "Rerun Checkpoint Workflow", WorkflowStatus.FAILED);
        Pipeline p1 = buildPipeline("p-1", "Stage 1", PipelineStatus.COMPLETED);
        Pipeline p2 = buildPipeline("p-2", "Stage 2", PipelineStatus.ERRORED);
        Pipeline p3 = buildPipeline("p-3", "Stage 3", PipelineStatus.ERRORED);

        WorkflowNode n1 = WorkflowNode.builder().workflow(wf).pipelineId("p-1").positionY(80.0).build();
        WorkflowNode n2 = WorkflowNode.builder().workflow(wf).pipelineId("p-2").positionY(220.0).build();
        WorkflowNode n3 = WorkflowNode.builder().workflow(wf).pipelineId("p-3").positionY(360.0).build();

        WorkflowEdge e12 = WorkflowEdge.builder().workflow(wf).sourcePipelineId("p-1").targetPipelineId("p-2").build();
        WorkflowEdge e23 = WorkflowEdge.builder().workflow(wf).sourcePipelineId("p-2").targetPipelineId("p-3").build();

        Query mockQuery = mock(Query.class);
        when(entityManager.createQuery(anyString())).thenReturn(mockQuery);
        when(mockQuery.setParameter(anyString(), any())).thenReturn(mockQuery);

        when(workflowRepository.findByIdAndOrgId("wf-1", orgId)).thenReturn(Optional.of(wf));
        when(nodeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of(n1, n2, n3));
        when(edgeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of(e12, e23));
        when(pipelineRepository.findAllById(anyList())).thenReturn(List.of(p1, p2, p3));
        when(pipelineRepository.findByOrgId(orgId)).thenReturn(List.of(p1, p2, p3));

        workflowService.performAction("wf-1", WorkflowActionRequest.builder()
                .action(WorkflowAction.RERUN_FROM_CHECKPOINT)
                .build());

        assertEquals(WorkflowStatus.RUNNING, wf.getStatus());
        assertEquals("p-2", wf.getCurrentPipelineId());
        assertEquals(PipelineStatus.COMPLETED, p1.getStatus());
        assertEquals(PipelineStatus.RUNNING, p2.getStatus());
        assertEquals(PipelineStatus.VALIDATED, p3.getStatus(), "Downstream stage p-3 must be reset to VALIDATED");

        ArgumentCaptor<PipelineJobEvent> jobCaptor = ArgumentCaptor.forClass(PipelineJobEvent.class);
        verify(kafkaTemplate).send(eq(KafkaTopics.PIPELINE_JOBS), jobCaptor.capture());
        assertEquals("p-2", jobCaptor.getValue().getPipelineId());
        assertEquals("RESUME", jobCaptor.getValue().getAction());
    }

    @Test
    @DisplayName("Phase 5: Parallel RERUN_FAILED_STAGE re-runs only the failed parallel branch while preserving completed sibling")
    void parallelRerunFailedStageReRunsOnlyFailedBranch() {
        Workflow wf = buildWorkflow("wf-1", "Parallel Rerun Workflow", WorkflowStatus.FAILED);
        Pipeline p1 = buildPipeline("p-1", "Root Step", PipelineStatus.COMPLETED);
        Pipeline p2 = buildPipeline("p-2", "Completed Sibling Branch", PipelineStatus.COMPLETED);
        Pipeline p3 = buildPipeline("p-3", "Failed Sibling Branch", PipelineStatus.ERRORED);
        Pipeline p4 = buildPipeline("p-4", "Join Step", PipelineStatus.VALIDATED);

        WorkflowNode n1 = WorkflowNode.builder().workflow(wf).pipelineId("p-1").positionX(260.0).positionY(80.0).build();
        WorkflowNode n2 = WorkflowNode.builder().workflow(wf).pipelineId("p-2").positionX(100.0).positionY(220.0).build();
        WorkflowNode n3 = WorkflowNode.builder().workflow(wf).pipelineId("p-3").positionX(420.0).positionY(220.0).build();
        WorkflowNode n4 = WorkflowNode.builder().workflow(wf).pipelineId("p-4").positionX(260.0).positionY(360.0).build();

        WorkflowEdge e12 = WorkflowEdge.builder().workflow(wf).sourcePipelineId("p-1").targetPipelineId("p-2").build();
        WorkflowEdge e13 = WorkflowEdge.builder().workflow(wf).sourcePipelineId("p-1").targetPipelineId("p-3").build();
        WorkflowEdge e24 = WorkflowEdge.builder().workflow(wf).sourcePipelineId("p-2").targetPipelineId("p-4").build();
        WorkflowEdge e34 = WorkflowEdge.builder().workflow(wf).sourcePipelineId("p-3").targetPipelineId("p-4").build();

        Query mockQuery = mock(Query.class);
        when(entityManager.createQuery(anyString())).thenReturn(mockQuery);
        when(mockQuery.setParameter(anyString(), any())).thenReturn(mockQuery);

        when(workflowRepository.findByIdAndOrgId("wf-1", orgId)).thenReturn(Optional.of(wf));
        when(nodeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of(n1, n2, n3, n4));
        when(edgeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of(e12, e13, e24, e34));
        when(pipelineRepository.findAllById(anyList())).thenReturn(List.of(p1, p2, p3, p4));
        when(pipelineRepository.findByOrgId(orgId)).thenReturn(List.of(p1, p2, p3, p4));

        workflowService.performAction("wf-1", WorkflowActionRequest.builder()
                .action(WorkflowAction.RERUN_FAILED_STAGE)
                .build());

        assertEquals(WorkflowStatus.RUNNING, wf.getStatus());
        assertEquals(PipelineStatus.COMPLETED, p1.getStatus(), "Root p-1 must remain COMPLETED");
        assertEquals(PipelineStatus.COMPLETED, p2.getStatus(), "Completed sibling p-2 must remain COMPLETED");
        assertEquals(PipelineStatus.RUNNING, p3.getStatus(), "Only failed branch p-3 must be restarted");
        assertEquals(PipelineStatus.VALIDATED, p4.getStatus(), "Downstream join p-4 must remain VALIDATED");
    }
}
