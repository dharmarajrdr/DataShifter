package com.datashifter.execution.services;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * Redis-backed distributed lease service with monotonic fencing epochs.
 */
@Service
@Slf4j
public class DistributedLeaseService {

    public static final String LEASE_KEY_PREFIX = "pipeline:lease:";
    public static final String EPOCH_KEY_PREFIX = "pipeline:epoch:";

    private static final String ACQUIRE_LUA =
            "local existing = redis.call('GET', KEYS[1])\n" +
            "if existing then\n" +
            "  local sep = string.find(existing, ':')\n" +
            "  local owner = sep and string.sub(existing, 1, sep - 1) or existing\n" +
            "  local ep = tonumber(redis.call('GET', KEYS[2]) or '0')\n" +
            "  return '0:' .. ep .. ':' .. owner\n" +
            "end\n" +
            "local newEpoch = redis.call('INCR', KEYS[2])\n" +
            "local value = ARGV[1] .. ':' .. newEpoch\n" +
            "redis.call('SET', KEYS[1], value, 'PX', tonumber(ARGV[2]))\n" +
            "return '1:' .. newEpoch .. ':' .. ARGV[1]";

    private static final String RENEW_LUA =
            "local existing = redis.call('GET', KEYS[1])\n" +
            "if existing == ARGV[1] then\n" +
            "  redis.call('PEXPIRE', KEYS[1], tonumber(ARGV[2]))\n" +
            "  return 1\n" +
            "end\n" +
            "return 0";

    private static final String RELEASE_LUA =
            "local existing = redis.call('GET', KEYS[1])\n" +
            "if existing == ARGV[1] then\n" +
            "  redis.call('DEL', KEYS[1])\n" +
            "  return 1\n" +
            "end\n" +
            "return 0";

    private final StringRedisTemplate redisTemplate;
    private final long leaseTtlMs;
    private final DefaultRedisScript<String> acquireScript;
    private final DefaultRedisScript<Long> renewScript;
    private final DefaultRedisScript<Long> releaseScript;

    public DistributedLeaseService(
            StringRedisTemplate redisTemplate,
            @Value("${datashifter.worker.lease-ttl-ms:15000}") long leaseTtlMs) {
        this.redisTemplate = redisTemplate;
        this.leaseTtlMs = leaseTtlMs;
        this.acquireScript = new DefaultRedisScript<>(ACQUIRE_LUA, String.class);
        this.renewScript = new DefaultRedisScript<>(RENEW_LUA, Long.class);
        this.releaseScript = new DefaultRedisScript<>(RELEASE_LUA, Long.class);
    }

    public record LeaseResult(boolean acquired, long epoch, String ownerNodeId) {}

    public LeaseResult acquireLease(UUID pipelineId, String nodeId) {
        String leaseKey = LEASE_KEY_PREFIX + pipelineId;
        String epochKey = EPOCH_KEY_PREFIX + pipelineId;

        String raw = redisTemplate.execute(
                acquireScript,
                List.of(leaseKey, epochKey),
                nodeId,
                String.valueOf(leaseTtlMs)
        );

        if (raw == null) {
            return new LeaseResult(false, getCurrentEpoch(pipelineId), null);
        }

        String[] parts = raw.split(":", 3);
        boolean acquired = "1".equals(parts[0]);
        long epoch = parts.length > 1 ? Long.parseLong(parts[1]) : 0L;
        String owner = parts.length > 2 ? parts[2] : null;
        return new LeaseResult(acquired, epoch, owner);
    }

    public boolean renewLease(UUID pipelineId, String nodeId, long epoch) {
        String leaseKey = LEASE_KEY_PREFIX + pipelineId;
        String expectedValue = nodeId + ":" + epoch;

        Long result = redisTemplate.execute(
                renewScript,
                List.of(leaseKey),
                expectedValue,
                String.valueOf(leaseTtlMs)
        );
        return Long.valueOf(1L).equals(result);
    }

    public boolean releaseLease(UUID pipelineId, String nodeId, long epoch) {
        String leaseKey = LEASE_KEY_PREFIX + pipelineId;
        String expectedValue = nodeId + ":" + epoch;

        Long result = redisTemplate.execute(
                releaseScript,
                List.of(leaseKey),
                expectedValue
        );
        return Long.valueOf(1L).equals(result);
    }

    public long getCurrentEpoch(UUID pipelineId) {
        String val = redisTemplate.opsForValue().get(EPOCH_KEY_PREFIX + pipelineId);
        if (val == null || val.isBlank()) {
            return 0L;
        }
        return Long.parseLong(val);
    }
}
