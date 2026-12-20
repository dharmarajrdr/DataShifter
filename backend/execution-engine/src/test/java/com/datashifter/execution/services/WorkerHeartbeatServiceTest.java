package com.datashifter.execution.services;

import com.datashifter.execution.services.WorkerHeartbeatService.ExecutionMode;
import com.datashifter.execution.services.WorkerHeartbeatService.HeartbeatPayload;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WorkerHeartbeatServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private RestTemplate restTemplate;

    private ObjectMapper objectMapper;
    private WorkerHeartbeatService heartbeatService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        heartbeatService = new WorkerHeartbeatService(
                redisTemplate,
                objectMapper,
                restTemplate,
                "worker-1",
                "group-a",
                ExecutionMode.PULL,
                5000L,
                15000L,
                "http://pipeline-service:8082"
        );
    }

    @Test
    @DisplayName("collectMetrics captures JVM/OS metrics and activePipelines count")
    void testCollectMetrics() {
        heartbeatService.incrementActivePipelines();
        heartbeatService.incrementActivePipelines();
        heartbeatService.decrementActivePipelines();

        HeartbeatPayload payload = heartbeatService.collectMetrics();

        assertEquals("worker-1", payload.nodeId());
        assertEquals("group-a", payload.deploymentGroupId());
        assertEquals(ExecutionMode.PULL, payload.executionMode());
        assertTrue(payload.cpuUsage() >= 0.0);
        assertTrue(payload.freeMemoryMb() >= 0L);
        assertTrue(payload.totalMemoryMb() > 0L);
        assertEquals(1, payload.activePipelines());
        assertNotNull(payload.timestamp());
    }

    @Test
    @DisplayName("publishHeartbeat writes payload to Redis with TTL and posts to pipeline-service")
    void testPublishHeartbeat() {
        when(restTemplate.postForEntity(anyString(), any(), eq(Void.class)))
                .thenReturn(ResponseEntity.ok().build());

        heartbeatService.publishHeartbeat();

        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(valueOperations).set(
                eq("worker:heartbeat:worker-1"),
                jsonCaptor.capture(),
                eq(Duration.ofMillis(15000L))
        );
        assertTrue(jsonCaptor.getValue().contains("\"nodeId\":\"worker-1\""));

        verify(restTemplate).postForEntity(
                eq("http://pipeline-service:8082/api/v1/worker-nodes/worker-1/heartbeat"),
                any(HeartbeatPayload.class),
                eq(Void.class)
        );
    }
}
