package com.datashifter.pipeline.services.implementations;

import com.datashifter.common.dtos.WorkflowDtos.WorkflowResponse;
import com.datashifter.common.enums.WorkflowStatus;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.models.Workflow;
import com.datashifter.common.models.WorkflowNode;
import com.datashifter.common.repositories.CommonWorkflowEdgeRepository;
import com.datashifter.common.repositories.CommonWorkflowNodeRepository;
import com.datashifter.common.repositories.CommonWorkflowRepository;
import com.datashifter.common.security.UserContext;
import com.datashifter.common.services.SubscriptionLimitChecker;
import com.datashifter.pipeline.repositories.NamespaceRepository;
import com.datashifter.pipeline.repositories.PipelineRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkflowGroupPropagationTest {

    @Mock
    private CommonWorkflowRepository workflowRepository;
    @Mock
    private CommonWorkflowNodeRepository nodeRepository;
    @Mock
    private CommonWorkflowEdgeRepository edgeRepository;
    @Mock
    private PipelineRepository pipelineRepository;
    @Mock
    private NamespaceRepository namespaceRepository;
    @Mock
    private EntityManager entityManager;
    @Mock
    private SubscriptionLimitChecker limitChecker;
    @Mock
    private WorkflowExecutionHelper executionHelper;
    @Mock
    private WorkflowCanvasHelper canvasHelper;
    @Mock
    private WorkflowCloneHelper cloneHelper;
    @Mock
    private WorkflowValidationHelper validationHelper;
    @Mock
    private WorkflowStatusPublisher statusPublisher;
    @Mock
    private WorkflowMapper workflowMapper;

    @InjectMocks
    private WorkflowServiceImpl workflowService;

    private static final String ORG_ID = "org-1";
    private static final String WORKFLOW_ID = "wf-1";
    private static final String GROUP_ID = "group-123";

    @BeforeEach
    void setUp() {
        UserContext.set(UserContext.Context.builder()
                .userId("user-1")
                .orgId(ORG_ID)
                .build());
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void deploy_propagatesDeploymentGroupIdAndLastDeploymentGroupIdToChildPipelines() {
        Workflow workflow = Workflow.builder()
                .orgId(ORG_ID)
                .status(WorkflowStatus.VALIDATED)
                .build();
        workflow.setId(WORKFLOW_ID);

        WorkflowNode node1 = WorkflowNode.builder().pipelineId("p1").build();
        node1.setId("n1");
        WorkflowNode node2 = WorkflowNode.builder().pipelineId("p2").build();
        node2.setId("n2");

        Pipeline p1 = Pipeline.builder().build();
        p1.setId("p1");
        Pipeline p2 = Pipeline.builder().build();
        p2.setId("p2");

        when(workflowRepository.findByIdAndOrgId(WORKFLOW_ID, ORG_ID)).thenReturn(Optional.of(workflow));
        when(nodeRepository.findByWorkflow_Id(WORKFLOW_ID)).thenReturn(List.of(node1, node2));
        when(pipelineRepository.findAllById(List.of("p1", "p2"))).thenReturn(List.of(p1, p2));
        when(workflowRepository.save(any(Workflow.class))).thenAnswer(inv -> inv.getArgument(0));
        when(workflowMapper.toFullResponse(any(Workflow.class))).thenReturn(WorkflowResponse.builder().id(WORKFLOW_ID).build());

        workflowService.deploy(WORKFLOW_ID, GROUP_ID);

        assertThat(workflow.getDeploymentGroupId()).isEqualTo(GROUP_ID);
        assertThat(workflow.getLastDeploymentGroupId()).isEqualTo(GROUP_ID);
        assertThat(p1.getDeploymentGroupId()).isEqualTo(GROUP_ID);
        assertThat(p1.getLastDeploymentGroupId()).isEqualTo(GROUP_ID);
        assertThat(p2.getDeploymentGroupId()).isEqualTo(GROUP_ID);
        assertThat(p2.getLastDeploymentGroupId()).isEqualTo(GROUP_ID);
        verify(pipelineRepository).saveAll(List.of(p1, p2));
    }

    @Test
    void undeploy_clearsDeploymentGroupIdOnChildPipelinesAndPreservesLastDeploymentGroupId() {
        Workflow workflow = Workflow.builder()
                .orgId(ORG_ID)
                .status(WorkflowStatus.DEPLOYED)
                .deploymentGroupId(GROUP_ID)
                .lastDeploymentGroupId(GROUP_ID)
                .build();
        workflow.setId(WORKFLOW_ID);

        WorkflowNode node1 = WorkflowNode.builder().pipelineId("p1").build();
        node1.setId("n1");
        Pipeline p1 = Pipeline.builder()
                .deploymentGroupId(GROUP_ID)
                .lastDeploymentGroupId(GROUP_ID)
                .build();
        p1.setId("p1");

        when(workflowRepository.findByIdAndOrgId(WORKFLOW_ID, ORG_ID)).thenReturn(Optional.of(workflow));
        when(nodeRepository.findByWorkflow_Id(WORKFLOW_ID)).thenReturn(List.of(node1));
        when(pipelineRepository.findAllById(List.of("p1"))).thenReturn(List.of(p1));
        when(workflowRepository.save(any(Workflow.class))).thenAnswer(inv -> inv.getArgument(0));
        when(workflowMapper.toFullResponse(any(Workflow.class))).thenReturn(WorkflowResponse.builder().id(WORKFLOW_ID).build());

        workflowService.undeploy(WORKFLOW_ID);

        assertThat(workflow.getDeploymentGroupId()).isNull();
        assertThat(workflow.getLastDeploymentGroupId()).isEqualTo(GROUP_ID);
        assertThat(p1.getDeploymentGroupId()).isNull();
        assertThat(p1.getLastDeploymentGroupId()).isEqualTo(GROUP_ID);
        verify(pipelineRepository).saveAll(List.of(p1));
    }
}
