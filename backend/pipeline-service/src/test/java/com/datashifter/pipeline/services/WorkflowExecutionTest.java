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

class WorkflowExecutionTest extends WorkflowServiceTestBase {

    @Test
    @DisplayName("Phase 3: Starts head pipeline on single valid chain and hands off to successor on COMPLETED")
    void startAndSequentialHandoffOnCompleted() {
        Workflow wf = buildWorkflow("wf-1", "Sequential Workflow", WorkflowStatus.READY);
        Pipeline p1 = buildPipeline("p-1", "Parent Table Migration", PipelineStatus.VALIDATED);
        Pipeline p2 = buildPipeline("p-2", "Child Table Migration", PipelineStatus.VALIDATED);

        WorkflowNode n1 = WorkflowNode.builder().workflow(wf).pipelineId("p-1").positionY(80.0).build();
        WorkflowNode n2 = WorkflowNode.builder().workflow(wf).pipelineId("p-2").positionY(220.0).build();
        WorkflowEdge e12 = WorkflowEdge.builder()
                .workflow(wf)
                .sourcePipelineId("p-1")
                .targetPipelineId("p-2")
                .onFailureAction(WorkflowFailureAction.STOP_WORKFLOW)
                .build();

        Query mockQuery = mock(Query.class);
        when(entityManager.createQuery(anyString())).thenReturn(mockQuery);
        when(mockQuery.setParameter(anyString(), any())).thenReturn(mockQuery);

        when(workflowRepository.findByIdAndOrgId("wf-1", orgId)).thenReturn(Optional.of(wf));
        when(nodeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of(n1, n2));
        when(edgeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of(e12));
        when(pipelineRepository.findAllById(anyList())).thenReturn(List.of(p1, p2));
        when(pipelineRepository.findByOrgId(orgId)).thenReturn(List.of(p1, p2));

        // 1. Start workflow -> starts head pipeline p-1
        WorkflowActionRequest startReq = WorkflowActionRequest.builder().action(WorkflowAction.START).build();
        workflowService.performAction("wf-1", startReq);

        assertEquals(WorkflowStatus.RUNNING, wf.getStatus());
        assertEquals("p-1", wf.getCurrentPipelineId());
        assertEquals(PipelineStatus.RUNNING, p1.getStatus());

        ArgumentCaptor<PipelineJobEvent> jobCaptor = ArgumentCaptor.forClass(PipelineJobEvent.class);
        verify(kafkaTemplate).send(eq(KafkaTopics.PIPELINE_JOBS), jobCaptor.capture());
        assertEquals("p-1", jobCaptor.getValue().getPipelineId());
        assertEquals("START", jobCaptor.getValue().getAction());

        // 2. Simulate p-1 COMPLETED -> triggers p-2
        when(nodeRepository.findByPipelineIdWithWorkflow("p-1")).thenReturn(Optional.of(n1));
        when(edgeRepository.findByWorkflow_IdAndSourcePipelineId("wf-1", "p-1")).thenReturn(List.of(e12));
        when(pipelineRepository.findById("p-1")).thenReturn(Optional.of(p1));
        when(pipelineRepository.findById("p-2")).thenReturn(Optional.of(p2));

        workflowService.handlePipelineStatusChange(StatusChangeEvent.builder()
                .pipelineId("p-1")
                .newStatus(PipelineStatus.COMPLETED)
                .timestamp(Instant.now())
                .build());

        assertEquals(PipelineStatus.COMPLETED, p1.getStatus());
        assertEquals(PipelineStatus.RUNNING, p2.getStatus());
        assertEquals("p-2", wf.getCurrentPipelineId());

        // 3. Simulate p-2 COMPLETED -> workflow finishes COMPLETED
        when(nodeRepository.findByPipelineIdWithWorkflow("p-2")).thenReturn(Optional.of(n2));
        when(edgeRepository.findByWorkflow_IdAndSourcePipelineId("wf-1", "p-2")).thenReturn(List.of());

        workflowService.handlePipelineStatusChange(StatusChangeEvent.builder()
                .pipelineId("p-2")
                .newStatus(PipelineStatus.COMPLETED)
                .timestamp(Instant.now())
                .build());

        assertEquals(PipelineStatus.COMPLETED, p2.getStatus());
        assertEquals(WorkflowStatus.COMPLETED, wf.getStatus());
        assertNull(wf.getCurrentPipelineId());
    }

    @Test
    @DisplayName("Phase 3: Supports PAUSE, RESUME, and STOP actions on an active workflow")
    void pauseResumeAndStopWorkflow() {
        Workflow wf = buildWorkflow("wf-1", "Controllable Workflow", WorkflowStatus.RUNNING);
        wf.setCurrentPipelineId("p-1");
        Pipeline p1 = buildPipeline("p-1", "Step 1", PipelineStatus.RUNNING);
        Pipeline p2 = buildPipeline("p-2", "Step 2", PipelineStatus.VALIDATED);
        WorkflowNode n1 = WorkflowNode.builder().workflow(wf).pipelineId("p-1").positionY(80.0).build();
        WorkflowNode n2 = WorkflowNode.builder().workflow(wf).pipelineId("p-2").positionY(220.0).build();
        WorkflowEdge e12 = WorkflowEdge.builder().workflow(wf).sourcePipelineId("p-1").targetPipelineId("p-2").build();

        when(workflowRepository.findByIdAndOrgId("wf-1", orgId)).thenReturn(Optional.of(wf));
        when(nodeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of(n1, n2));
        when(edgeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of(e12));
        when(pipelineRepository.findAllById(anyList())).thenReturn(List.of(p1, p2));
        lenient().when(pipelineRepository.findById("p-1")).thenReturn(Optional.of(p1));

        // 1. PAUSE
        workflowService.performAction("wf-1", WorkflowActionRequest.builder().action(WorkflowAction.PAUSE).build());
        assertEquals(WorkflowStatus.PAUSED, wf.getStatus());
        assertEquals(PipelineStatus.PAUSED, p1.getStatus());

        // 2. RESUME
        workflowService.performAction("wf-1", WorkflowActionRequest.builder().action(WorkflowAction.RESUME).build());
        assertEquals(WorkflowStatus.RUNNING, wf.getStatus());
        assertEquals(PipelineStatus.RUNNING, p1.getStatus());

        // 3. STOP
        workflowService.performAction("wf-1", WorkflowActionRequest.builder().action(WorkflowAction.STOP).build());
        assertEquals(WorkflowStatus.STOPPED, wf.getStatus());
        assertNull(wf.getCurrentPipelineId());
        assertEquals(PipelineStatus.ERRORED, p1.getStatus());
        assertEquals(PipelineStatus.VALIDATED, p2.getStatus());
    }

    @Test
    @DisplayName("Phase 5: Parallel fan-out triggers sibling branches concurrently and fan-in join waits for all predecessors")
    void parallelFanOutAndFanInJoinExecution() {
        Workflow wf = buildWorkflow("wf-1", "Diamond Parallel Workflow", WorkflowStatus.READY);
        Pipeline p1 = buildPipeline("p-1", "Root Step", PipelineStatus.VALIDATED);
        Pipeline p2 = buildPipeline("p-2", "Parallel Branch A", PipelineStatus.VALIDATED);
        Pipeline p3 = buildPipeline("p-3", "Parallel Branch B", PipelineStatus.VALIDATED);
        Pipeline p4 = buildPipeline("p-4", "Join Step", PipelineStatus.VALIDATED);

        WorkflowNode n1 = WorkflowNode.builder().workflow(wf).pipelineId("p-1").positionX(260.0).positionY(80.0).build();
        WorkflowNode n2 = WorkflowNode.builder().workflow(wf).pipelineId("p-2").positionX(100.0).positionY(220.0).build();
        WorkflowNode n3 = WorkflowNode.builder().workflow(wf).pipelineId("p-3").positionX(420.0).positionY(220.0).build();
        WorkflowNode n4 = WorkflowNode.builder().workflow(wf).pipelineId("p-4").positionX(260.0).positionY(360.0).build();

        WorkflowEdge e12 = WorkflowEdge.builder().workflow(wf).sourcePipelineId("p-1").targetPipelineId("p-2").onFailureAction(WorkflowFailureAction.STOP_WORKFLOW).build();
        WorkflowEdge e13 = WorkflowEdge.builder().workflow(wf).sourcePipelineId("p-1").targetPipelineId("p-3").onFailureAction(WorkflowFailureAction.STOP_WORKFLOW).build();
        WorkflowEdge e24 = WorkflowEdge.builder().workflow(wf).sourcePipelineId("p-2").targetPipelineId("p-4").onFailureAction(WorkflowFailureAction.STOP_WORKFLOW).build();
        WorkflowEdge e34 = WorkflowEdge.builder().workflow(wf).sourcePipelineId("p-3").targetPipelineId("p-4").onFailureAction(WorkflowFailureAction.STOP_WORKFLOW).build();

        Query mockQuery = mock(Query.class);
        when(entityManager.createQuery(anyString())).thenReturn(mockQuery);
        when(mockQuery.setParameter(anyString(), any())).thenReturn(mockQuery);

        when(workflowRepository.findByIdAndOrgId("wf-1", orgId)).thenReturn(Optional.of(wf));
        when(nodeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of(n1, n2, n3, n4));
        when(edgeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of(e12, e13, e24, e34));
        when(pipelineRepository.findAllById(anyList())).thenReturn(List.of(p1, p2, p3, p4));
        when(pipelineRepository.findByOrgId(orgId)).thenReturn(List.of(p1, p2, p3, p4));
        lenient().when(pipelineRepository.findById("p-1")).thenReturn(Optional.of(p1));
        lenient().when(pipelineRepository.findById("p-2")).thenReturn(Optional.of(p2));
        lenient().when(pipelineRepository.findById("p-3")).thenReturn(Optional.of(p3));
        lenient().when(pipelineRepository.findById("p-4")).thenReturn(Optional.of(p4));
        lenient().when(nodeRepository.findByPipelineIdWithWorkflow("p-1")).thenReturn(Optional.of(n1));
        lenient().when(nodeRepository.findByPipelineIdWithWorkflow("p-2")).thenReturn(Optional.of(n2));
        lenient().when(nodeRepository.findByPipelineIdWithWorkflow("p-3")).thenReturn(Optional.of(n3));
        lenient().when(nodeRepository.findByPipelineIdWithWorkflow("p-4")).thenReturn(Optional.of(n4));

        // 1. Start workflow -> starts only root p-1
        workflowService.performAction("wf-1", WorkflowActionRequest.builder().action(WorkflowAction.START).build());
        assertEquals(PipelineStatus.RUNNING, p1.getStatus());
        assertEquals(PipelineStatus.VALIDATED, p2.getStatus());
        assertEquals(PipelineStatus.VALIDATED, p3.getStatus());

        // 2. Root p-1 completes -> triggers BOTH p-2 and p-3 in parallel!
        workflowService.handlePipelineStatusChange(StatusChangeEvent.builder()
                .pipelineId("p-1")
                .newStatus(PipelineStatus.COMPLETED)
                .timestamp(Instant.now())
                .build());
        assertEquals(PipelineStatus.COMPLETED, p1.getStatus());
        assertEquals(PipelineStatus.RUNNING, p2.getStatus(), "Branch A must start in parallel");
        assertEquals(PipelineStatus.RUNNING, p3.getStatus(), "Branch B must start in parallel");
        assertEquals(PipelineStatus.VALIDATED, p4.getStatus(), "Join step p-4 must wait");

        // 3. Branch A (p-2) completes while Branch B (p-3) is still RUNNING -> p-4 must NOT start yet
        workflowService.handlePipelineStatusChange(StatusChangeEvent.builder()
                .pipelineId("p-2")
                .newStatus(PipelineStatus.COMPLETED)
                .timestamp(Instant.now())
                .build());
        assertEquals(PipelineStatus.COMPLETED, p2.getStatus());
        assertEquals(PipelineStatus.RUNNING, p3.getStatus());
        assertEquals(PipelineStatus.VALIDATED, p4.getStatus(), "Join step p-4 must still wait for p-3");
        assertEquals(WorkflowStatus.RUNNING, wf.getStatus());

        // 4. Branch B (p-3) completes -> now all predecessors of p-4 are COMPLETED -> p-4 starts!
        workflowService.handlePipelineStatusChange(StatusChangeEvent.builder()
                .pipelineId("p-3")
                .newStatus(PipelineStatus.COMPLETED)
                .timestamp(Instant.now())
                .build());
        assertEquals(PipelineStatus.COMPLETED, p3.getStatus());
        assertEquals(PipelineStatus.RUNNING, p4.getStatus(), "Join step p-4 must start once both p-2 and p-3 complete");

        // 5. Join step p-4 completes -> workflow completes
        workflowService.handlePipelineStatusChange(StatusChangeEvent.builder()
                .pipelineId("p-4")
                .newStatus(PipelineStatus.COMPLETED)
                .timestamp(Instant.now())
                .build());
        assertEquals(PipelineStatus.COMPLETED, p4.getStatus());
        assertEquals(WorkflowStatus.COMPLETED, wf.getStatus());
    }

    @Test
    @DisplayName("Phase 5: Automatically hands off from Batch migration to continuous CDC pipeline and injects snapshot SCN")
    void startAndHandoffToCdcWithSnapshotScnPropagation() {
        Workflow wf = buildWorkflow("wf-cdc-1", "Batch to CDC Workflow", WorkflowStatus.READY);
        Pipeline p1Batch = buildPipeline("p-1", "Oracle Initial Migration", PipelineStatus.VALIDATED);
        p1Batch.setPipelineMode(PipelineMode.BATCH);
        p1Batch.setCdcStartingScn("2489104250"); // SCN captured during initial migration chunking

        Pipeline p2Cdc = buildPipeline("p-2", "Oracle CDC Continuous Sync", PipelineStatus.VALIDATED);
        p2Cdc.setPipelineMode(PipelineMode.CDC);
        p2Cdc.setCdcDirectoryPath("/u01/app/oracle/dirdat");
        p2Cdc.setCdcFilePattern("aa.*");
        p2Cdc.setCdcStartingScn(null); // Unset, must be injected by hand-off

        WorkflowNode n1 = WorkflowNode.builder().workflow(wf).pipelineId("p-1").positionY(80.0).build();
        WorkflowNode n2 = WorkflowNode.builder().workflow(wf).pipelineId("p-2").positionY(220.0).build();
        WorkflowEdge e12 = WorkflowEdge.builder()
                .workflow(wf)
                .sourcePipelineId("p-1")
                .targetPipelineId("p-2")
                .onFailureAction(WorkflowFailureAction.STOP_WORKFLOW)
                .build();

        Query mockQuery = mock(Query.class);
        when(entityManager.createQuery(anyString())).thenReturn(mockQuery);
        when(mockQuery.setParameter(anyString(), any())).thenReturn(mockQuery);

        when(workflowRepository.findByIdAndOrgId("wf-cdc-1", orgId)).thenReturn(Optional.of(wf));
        when(nodeRepository.findByWorkflow_Id("wf-cdc-1")).thenReturn(List.of(n1, n2));
        when(edgeRepository.findByWorkflow_Id("wf-cdc-1")).thenReturn(List.of(e12));
        when(pipelineRepository.findAllById(anyList())).thenReturn(List.of(p1Batch, p2Cdc));
        when(pipelineRepository.findByOrgId(orgId)).thenReturn(List.of(p1Batch, p2Cdc));

        // 1. Start workflow -> starts initial batch pipeline p-1
        WorkflowActionRequest startReq = WorkflowActionRequest.builder().action(WorkflowAction.START).build();
        workflowService.performAction("wf-cdc-1", startReq);

        assertEquals(WorkflowStatus.RUNNING, wf.getStatus());
        assertEquals("p-1", wf.getCurrentPipelineId());
        assertEquals(PipelineStatus.RUNNING, p1Batch.getStatus());

        // 2. Initial batch pipeline completes -> triggers downstream CDC pipeline p-2
        when(nodeRepository.findByPipelineIdWithWorkflow("p-1")).thenReturn(Optional.of(n1));
        when(edgeRepository.findByWorkflow_IdAndSourcePipelineId("wf-cdc-1", "p-1")).thenReturn(List.of(e12));
        lenient().when(pipelineRepository.findById("p-1")).thenReturn(Optional.of(p1Batch));
        lenient().when(pipelineRepository.findById("p-2")).thenReturn(Optional.of(p2Cdc));

        workflowService.handlePipelineStatusChange(StatusChangeEvent.builder()
                .pipelineId("p-1")
                .newStatus(PipelineStatus.COMPLETED)
                .timestamp(Instant.now())
                .build());

        // 3. Verify downstream CDC pipeline received starting SCN from batch pipeline
        assertEquals(PipelineStatus.COMPLETED, p1Batch.getStatus());
        assertEquals(PipelineStatus.RUNNING, p2Cdc.getStatus());
        assertEquals("2489104250", p2Cdc.getCdcStartingScn(), "Downstream CDC pipeline must inherit SCN from upstream batch");
        assertEquals("p-2", wf.getCurrentPipelineId());
        assertEquals(WorkflowStatus.RUNNING, wf.getStatus(), "Workflow must remain RUNNING while CDC pipeline streams");

        ArgumentCaptor<PipelineJobEvent> jobCaptor = ArgumentCaptor.forClass(PipelineJobEvent.class);
        verify(kafkaTemplate, atLeastOnce()).send(eq(KafkaTopics.PIPELINE_JOBS), jobCaptor.capture());
        PipelineJobEvent latestJob = jobCaptor.getAllValues().get(jobCaptor.getAllValues().size() - 1);
        assertEquals("p-2", latestJob.getPipelineId());
        assertEquals("START", latestJob.getAction());
    }
}
