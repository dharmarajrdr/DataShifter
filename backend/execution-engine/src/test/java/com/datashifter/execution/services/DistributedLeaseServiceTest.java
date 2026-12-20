package com.datashifter.execution.services;

import com.datashifter.execution.services.DistributedLeaseService.LeaseResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DistributedLeaseServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private DistributedLeaseService leaseService;
    private UUID pipelineId;

    @BeforeEach
    void setUp() {
        leaseService = new DistributedLeaseService(redisTemplate, 15000L);
        pipelineId = UUID.randomUUID();
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    @DisplayName("acquireLease succeeds when no active lease exists and increments epoch")
    @SuppressWarnings("unchecked")
    void testAcquireLeaseSuccess() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), eq("node-1"), eq("15000")))
                .thenReturn("1:1:node-1");

        LeaseResult result = leaseService.acquireLease(pipelineId, "node-1");

        assertTrue(result.acquired());
        assertEquals(1L, result.epoch());
        assertEquals("node-1", result.ownerNodeId());
    }

    @Test
    @DisplayName("acquireLease blocks second node when lease is already held")
    @SuppressWarnings("unchecked")
    void testAcquireLeaseContention() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), eq("node-2"), eq("15000")))
                .thenReturn("0:1:node-1");

        LeaseResult result = leaseService.acquireLease(pipelineId, "node-2");

        assertFalse(result.acquired());
        assertEquals(1L, result.epoch());
        assertEquals("node-1", result.ownerNodeId());
    }

    @Test
    @DisplayName("renewLease succeeds only when nodeId and epoch match")
    @SuppressWarnings("unchecked")
    void testRenewLease() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), eq("node-1:1"), eq("15000")))
                .thenReturn(1L);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), eq("node-2:1"), eq("15000")))
                .thenReturn(0L);

        assertTrue(leaseService.renewLease(pipelineId, "node-1", 1L));
        assertFalse(leaseService.renewLease(pipelineId, "node-2", 1L));
    }

    @Test
    @DisplayName("releaseLease succeeds only when nodeId and epoch match")
    @SuppressWarnings("unchecked")
    void testReleaseLease() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), eq("node-1:1")))
                .thenReturn(1L);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), eq("node-1:2")))
                .thenReturn(0L);

        assertTrue(leaseService.releaseLease(pipelineId, "node-1", 1L));
        assertFalse(leaseService.releaseLease(pipelineId, "node-1", 2L));
    }

    @Test
    @DisplayName("failover after expiry acquires lease with incremented epoch")
    @SuppressWarnings("unchecked")
    void testFailoverAfterExpiryIncrementsEpoch() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), eq("node-1"), eq("15000")))
                .thenReturn("1:1:node-1");
        when(redisTemplate.execute(any(RedisScript.class), anyList(), eq("node-2"), eq("15000")))
                .thenReturn("1:2:node-2");

        LeaseResult first = leaseService.acquireLease(pipelineId, "node-1");
        LeaseResult failover = leaseService.acquireLease(pipelineId, "node-2");

        assertTrue(first.acquired());
        assertEquals(1L, first.epoch());
        assertTrue(failover.acquired());
        assertEquals(2L, failover.epoch());
        assertEquals("node-2", failover.ownerNodeId());
    }

    @Test
    @DisplayName("getCurrentEpoch returns stored epoch or 0 when absent")
    void testGetCurrentEpoch() {
        when(valueOperations.get(DistributedLeaseService.EPOCH_KEY_PREFIX + pipelineId))
                .thenReturn("4")
                .thenReturn(null);

        assertEquals(4L, leaseService.getCurrentEpoch(pipelineId));
        assertEquals(0L, leaseService.getCurrentEpoch(pipelineId));
    }
}
