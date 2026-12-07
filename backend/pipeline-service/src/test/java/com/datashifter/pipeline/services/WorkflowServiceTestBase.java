package com.datashifter.pipeline.services;

import com.datashifter.common.enums.Permissions;
import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.enums.WorkflowStatus;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.models.Workflow;
import com.datashifter.common.repositories.CommonWorkflowEdgeRepository;
import com.datashifter.common.repositories.CommonWorkflowNodeRepository;
import com.datashifter.common.repositories.CommonWorkflowRepository;
import com.datashifter.common.security.UserContext;
import com.datashifter.common.services.SubscriptionLimitChecker;
import com.datashifter.connector.repositories.ConnectionRepository;
import com.datashifter.pipeline.repositories.NamespaceRepository;
import com.datashifter.pipeline.repositories.PipelineRepository;
import com.datashifter.pipeline.services.implementations.MappingService;
import com.datashifter.pipeline.services.implementations.PipelineAdapterValidator;
import com.datashifter.pipeline.services.implementations.PipelineServiceImpl;
import com.datashifter.pipeline.services.implementations.WorkflowServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.Instant;
import java.util.Collections;
import java.util.Set;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
abstract class WorkflowServiceTestBase {

    @Mock
    protected CommonWorkflowRepository workflowRepository;
    @Mock
    protected CommonWorkflowNodeRepository nodeRepository;
    @Mock
    protected CommonWorkflowEdgeRepository edgeRepository;
    @Mock
    protected PipelineRepository pipelineRepository;
    @Mock
    protected NamespaceRepository namespaceRepository;
    @Mock
    protected ConnectionRepository connectionRepository;
    @Mock
    protected EntityManager entityManager;
    @Mock
    protected KafkaTemplate<String, Object> kafkaTemplate;
    @Mock
    protected StringRedisTemplate redisTemplate;
    @Mock
    protected HashOperations<String, Object, Object> hashOperations;
    @Mock
    protected SubscriptionLimitChecker limitChecker;
    @Mock
    protected MappingService mappingService;
    @Mock
    protected ObjectMapper objectMapper;
    @Mock
    protected PipelineAdapterValidator pipelineAdapterValidator;

    @InjectMocks
    protected WorkflowServiceImpl workflowService;

    @InjectMocks
    protected PipelineServiceImpl pipelineService;

    protected final String orgId = "org-1";
    protected final String userId = "user-1";

    @BeforeEach
    void setUp() {
        UserContext.set(UserContext.Context.builder()
                .orgId(orgId)
                .userId(userId)
                .permissions(Set.of(Permissions.ALL.toArray(new String[0])))
                .build());
        lenient().when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        lenient().when(hashOperations.entries(anyString())).thenReturn(Collections.emptyMap());
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    protected Pipeline buildPipeline(String id, String name, PipelineStatus status) {
        Pipeline p = Pipeline.builder()
                .name(name)
                .status(status)
                .sourceConnectionId("conn-src")
                .targetConnectionId("conn-tgt")
                .build();
        p.setId(id);
        p.setCreatedAt(Instant.now());
        return p;
    }

    protected Workflow buildWorkflow(String id, String name, WorkflowStatus status) {
        Workflow w = Workflow.builder()
                .orgId(orgId)
                .name(name)
                .status(status)
                .build();
        w.setId(id);
        w.setCreatedAt(Instant.now());
        return w;
    }
}
