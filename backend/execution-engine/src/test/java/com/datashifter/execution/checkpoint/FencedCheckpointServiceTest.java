package com.datashifter.execution.checkpoint;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FencedCheckpointServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private HashOperations<String, Object, Object> hashOperations;

    private FencedCheckpointService service;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        service = new FencedCheckpointService(redisTemplate);
    }

    @Test
    void saveAndLoadCheckpoint_succeedsWhenNoPriorEpoch() {
        UUID pipelineId = UUID.randomUUID();
        String stage = "users";
        String key = "checkpoint:fenced:" + pipelineId + ":" + stage;

        when(hashOperations.get(key, "epoch")).thenReturn(null);
        when(hashOperations.get(key, "offset")).thenReturn("100");

        service.saveCheckpoint(pipelineId, stage, 100L, 1L);

        verify(hashOperations).putAll(key, Map.of("offset", "100", "epoch", "1"));
        Optional<Long> loaded = service.loadCheckpoint(pipelineId, stage);
        assertEquals(Optional.of(100L), loaded);
    }

    @Test
    void saveCheckpoint_succeedsWhenEpochIsEqualOrHigher() {
        UUID pipelineId = UUID.randomUUID();
        String stage = "orders";
        String key = "checkpoint:fenced:" + pipelineId + ":" + stage;

        when(hashOperations.get(key, "epoch")).thenReturn("2");

        service.saveCheckpoint(pipelineId, stage, 250L, 2L);
        service.saveCheckpoint(pipelineId, stage, 300L, 3L);

        verify(hashOperations).putAll(key, Map.of("offset", "250", "epoch", "2"));
        verify(hashOperations).putAll(key, Map.of("offset", "300", "epoch", "3"));
    }

    @Test
    void saveCheckpoint_rejectsStaleEpochWithIllegalStateException() {
        UUID pipelineId = UUID.randomUUID();
        String stage = "orders";
        String key = "checkpoint:fenced:" + pipelineId + ":" + stage;

        when(hashOperations.get(key, "epoch")).thenReturn("5");

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> service.saveCheckpoint(pipelineId, stage, 999L, 4L));

        assertTrue(ex.getMessage().contains("Stale epoch 4"));
        verify(hashOperations, never()).putAll(anyString(), anyMap());
    }

    @Test
    void clearCheckpoints_deletesAllKeysForPipeline() {
        UUID pipelineId = UUID.randomUUID();
        String pattern = "checkpoint:fenced:" + pipelineId + ":*";
        Set<String> keys = Set.of(
                "checkpoint:fenced:" + pipelineId + ":users",
                "checkpoint:fenced:" + pipelineId + ":orders"
        );

        when(redisTemplate.keys(pattern)).thenReturn(keys);

        service.clearCheckpoints(pipelineId);

        verify(redisTemplate).delete(keys);
    }
}
