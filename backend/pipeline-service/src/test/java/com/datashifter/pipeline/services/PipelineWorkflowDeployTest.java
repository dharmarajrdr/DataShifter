package com.datashifter.pipeline.services;

import com.datashifter.common.dtos.PipelineDtos.PipelineResponse;
import com.datashifter.common.dtos.PipelineDtos.UpdatePipelineRequest;
import com.datashifter.common.dtos.WorkflowDtos.UpdateWorkflowRequest;
import com.datashifter.common.dtos.WorkflowDtos.WorkflowResponse;
import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.enums.WorkflowStatus;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.models.Workflow;
import com.datashifter.common.models.WorkflowNode;
import com.datashifter.common.repositories.CommonWorkflowNodeRepository;
import com.datashifter.common.repositories.CommonWorkflowRepository;
import com.datashifter.common.security.UserContext;
import com.datashifter.pipeline.repositories.PipelineRepository;
import com.datashifter.pipeline.services.implementations.PipelineMapper;
import com.datashifter.pipeline.services.implementations.PipelineServiceImpl;
import com.datashifter.pipeline.services.implementations.WorkflowMapper;
import com.datashifter.pipeline.services.implementations.WorkflowServiceImpl;
import com.datashifter.pipeline.services.interfaces.CdcCheckpointService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PipelineWorkflowDeployTest {

    @Mock private PipelineRepository pipelineRepository;
    @Mock private CommonWorkflowNodeRepository workflowNodeRepository;
    @Mock private PipelineMapper pipelineMapper;
    @Mock private CdcCheckpointService cdcCheckpointService;

    @InjectMocks
    private PipelineServiceImpl pipelineService;

    @Mock private CommonWorkflowRepository workflowRepository;
    @Mock private WorkflowMapper workflowMapper;

    @InjectMocks
    private WorkflowServiceImpl workflowService;

    @BeforeEach
    void setUp() {
        UserContext.set(UserContext.Context.builder().userId("user-1").orgId("org-1").build());
        ReflectionTestUtils.setField(pipelineService, "cdcCheckpointService", cdcCheckpointService);
        ReflectionTestUtils.setField(workflowService, "cdcCheckpointService", cdcCheckpointService);
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void deployPipelineSucceedsWhenValidatedAndStandalone() {
        Pipeline p = Pipeline.builder().name("p1").status(PipelineStatus.VALIDATED).build();
        p.setId("pipe-1");
        when(pipelineMapper.findEntity("pipe-1")).thenReturn(p);
        when(workflowNodeRepository.findByPipelineIdWithWorkflow("pipe-1")).thenReturn(Optional.empty());
        when(pipelineRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(pipelineMapper.toResponse(any())).thenReturn(PipelineResponse.builder().id("pipe-1").status(PipelineStatus.DEPLOYED).build());

        PipelineResponse res = pipelineService.deploy("pipe-1", "dg-1");
        assertEquals(PipelineStatus.DEPLOYED, res.getStatus());
        assertEquals("dg-1", p.getDeploymentGroupId());
        assertEquals("dg-1", p.getLastDeploymentGroupId());
    }

    @Test
    void deployPipelineRejectsWhenAttachedToWorkflow() {
        Pipeline p = Pipeline.builder().name("p1").status(PipelineStatus.VALIDATED).build();
        p.setId("pipe-1");
        when(pipelineMapper.findEntity("pipe-1")).thenReturn(p);
        when(workflowNodeRepository.findByPipelineIdWithWorkflow("pipe-1")).thenReturn(Optional.of(new WorkflowNode()));

        assertThrows(IllegalStateException.class, () -> pipelineService.deploy("pipe-1", "dg-1"));
        verify(pipelineRepository, never()).save(any());
    }

    @Test
    void undeployPipelineClearsCheckpointAndTransitionsToValidated() {
        Pipeline p = Pipeline.builder().name("p1").status(PipelineStatus.DEPLOYED)
                .deploymentGroupId("dg-1").lastDeploymentGroupId("dg-1").build();
        p.setId("pipe-1");
        when(pipelineMapper.findEntity("pipe-1")).thenReturn(p);
        when(pipelineRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(pipelineMapper.toResponse(any())).thenReturn(PipelineResponse.builder().id("pipe-1").status(PipelineStatus.VALIDATED).build());

        PipelineResponse res = pipelineService.undeploy("pipe-1");
        assertEquals(PipelineStatus.VALIDATED, res.getStatus());
        assertNull(p.getDeploymentGroupId());
        assertEquals("dg-1", p.getLastDeploymentGroupId());
        verify(cdcCheckpointService).clearCheckpoint("pipe-1");
    }

    @Test
    void updatePipelineRejectsWhenDeployedOrRunning() {
        Pipeline p = Pipeline.builder().name("p1").status(PipelineStatus.DEPLOYED).build();
        p.setId("pipe-1");
        when(pipelineMapper.findEntity("pipe-1")).thenReturn(p);

        assertThrows(IllegalStateException.class, () -> pipelineService.update("pipe-1", new UpdatePipelineRequest()));
    }

    @Test
    void deployAndUndeployWorkflowClearsChildCheckpoints() {
        Workflow wf = Workflow.builder().name("wf1").orgId("org-1").status(WorkflowStatus.VALIDATED).build();
        wf.setId("wf-1");
        WorkflowNode node = WorkflowNode.builder().workflow(wf).pipelineId("pipe-child").build();

        when(workflowRepository.findByIdAndOrgId("wf-1", "org-1")).thenReturn(Optional.of(wf));
        when(workflowRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(workflowMapper.toFullResponse(any())).thenAnswer(inv ->
                WorkflowResponse.builder().id("wf-1").status(((Workflow) inv.getArgument(0)).getStatus()).build());
        when(workflowNodeRepository.findByWorkflow_Id("wf-1")).thenReturn(List.of(node));

        WorkflowResponse deployed = workflowService.deploy("wf-1", "dg-2");
        assertEquals(WorkflowStatus.DEPLOYED, deployed.getStatus());
        assertEquals("dg-2", wf.getDeploymentGroupId());
        assertEquals("dg-2", wf.getLastDeploymentGroupId());

        WorkflowResponse undeployed = workflowService.undeploy("wf-1");
        assertEquals(WorkflowStatus.VALIDATED, undeployed.getStatus());
        assertNull(wf.getDeploymentGroupId());
        assertEquals("dg-2", wf.getLastDeploymentGroupId());
        verify(cdcCheckpointService).clearCheckpoint("pipe-child");
    }

    @Test
    void updateWorkflowRejectsWhenDeployed() {
        Workflow wf = Workflow.builder().name("wf1").orgId("org-1").status(WorkflowStatus.DEPLOYED).build();
        wf.setId("wf-1");
        when(workflowRepository.findByIdAndOrgId("wf-1", "org-1")).thenReturn(Optional.of(wf));

        assertThrows(IllegalStateException.class, () -> workflowService.update("wf-1", new UpdateWorkflowRequest()));
    }
}
