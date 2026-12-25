package com.datashifter.pipeline.services.implementations;

import com.datashifter.common.dtos.PipelineDtos.PipelineAction;
import com.datashifter.common.dtos.PipelineDtos.PipelineActionRequest;
import com.datashifter.common.enums.ErrorType;
import com.datashifter.common.enums.Permissions;
import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.models.ErrorLog;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.repositories.CommonErrorLogRepository;
import com.datashifter.common.repositories.CommonWorkflowNodeRepository;
import com.datashifter.common.security.UserContext;
import com.datashifter.common.services.SubscriptionLimitChecker;
import com.datashifter.pipeline.models.DeploymentGroup;
import com.datashifter.pipeline.models.WorkerNode;
import com.datashifter.pipeline.models.WorkerNodeStatus;
import com.datashifter.pipeline.repositories.DeploymentGroupRepository;
import com.datashifter.pipeline.repositories.PipelineRepository;
import com.datashifter.pipeline.repositories.WorkerNodeRepository;
import com.datashifter.pipeline.services.interfaces.WorkflowService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OfflineGroupFailureTest {

    @Mock private PipelineMapper pipelineMapper;
    @Mock private PipelineRepository repository;
    @Mock private EntityManager entityManager;
    @Mock private KafkaTemplate<String, Object> kafkaTemplate;
    @Mock private StringRedisTemplate redisTemplate;
    @Mock private SubscriptionLimitChecker limitChecker;
    @Mock private MappingService mappingService;
    @Mock private ObjectMapper objectMapper;
    @Mock private CommonWorkflowNodeRepository workflowNodeRepository;
    @Mock private WorkflowService workflowService;
    @Mock private EngineLivenessService engineLivenessService;
    @Mock private PipelineAdapterValidator pipelineAdapterValidator;
    @Mock private DeploymentGroupRepository deploymentGroupRepository;
    @Mock private WorkerNodeRepository workerNodeRepository;
    @Mock private CommonErrorLogRepository errorLogRepository;

    private PipelineActionHelper helper;
    private MockedStatic<UserContext> userContextMock;

    @BeforeEach
    void setUp() {
        helper = new PipelineActionHelper(
                pipelineMapper, repository, entityManager, kafkaTemplate, redisTemplate,
                limitChecker, mappingService, objectMapper, workflowNodeRepository,
                workflowService, engineLivenessService, pipelineAdapterValidator,
                deploymentGroupRepository, workerNodeRepository, errorLogRepository
        );
        userContextMock = mockStatic(UserContext.class);
        userContextMock.when(() -> UserContext.assertPermission(Permissions.PIPELINE_RUN)).thenAnswer(inv -> null);
        userContextMock.when(UserContext::getCurrentOrgId).thenReturn("org-1");
    }

    @AfterEach
    void tearDown() {
        userContextMock.close();
    }

    @Test
    void startPipeline_allNodesOffline_transitionsToFailedAndLogsError() {
        UUID groupId = UUID.randomUUID();
        String pipelineId = "pipe-1";

        Pipeline pipeline = new Pipeline();
        pipeline.setId(pipelineId);
        pipeline.setStatus(PipelineStatus.VALIDATED);
        pipeline.setDeploymentGroupId(groupId.toString());

        WorkerNode offlineNode = WorkerNode.builder()
                .id(UUID.randomUUID())
                .name("worker-1")
                .host("10.0.0.1")
                .port(8080)
                .status(WorkerNodeStatus.OFFLINE)
                .build();

        DeploymentGroup group = DeploymentGroup.builder()
                .id(groupId)
                .name("prod-group")
                .nodes(Set.of(offlineNode))
                .build();

        when(pipelineMapper.findEntity(pipelineId)).thenReturn(pipeline);
        when(workflowNodeRepository.findByPipelineIdWithWorkflow(pipelineId)).thenReturn(Optional.empty());
        when(repository.findByOrgId("org-1")).thenReturn(List.of());
        when(engineLivenessService.isEngineAlive()).thenReturn(true);
        when(deploymentGroupRepository.findById(groupId)).thenReturn(Optional.of(group));

        PipelineActionRequest request = new PipelineActionRequest();
        request.setAction(PipelineAction.START);

        DatashifterException ex = assertThrows(DatashifterException.class,
                () -> helper.performAction(pipelineId, request));

        assertTrue(ex.getMessage().contains("No ONLINE worker nodes available in Deployment Group prod-group"));
        assertEquals(PipelineStatus.FAILED, pipeline.getStatus());
        verify(repository).save(pipeline);

        ArgumentCaptor<ErrorLog> logCaptor = ArgumentCaptor.forClass(ErrorLog.class);
        verify(errorLogRepository).save(logCaptor.capture());
        ErrorLog savedLog = logCaptor.getValue();
        assertEquals(pipelineId, savedLog.getPipelineId());
        assertEquals(ErrorType.CONNECTION_LOST, savedLog.getErrorType());
        assertTrue(savedLog.getErrorMessage().contains("No ONLINE worker nodes available in Deployment Group prod-group"));
    }
}
