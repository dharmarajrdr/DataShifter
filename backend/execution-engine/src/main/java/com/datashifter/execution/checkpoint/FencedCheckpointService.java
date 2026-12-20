package com.datashifter.execution.checkpoint;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Manages epoch-fenced pipeline checkpoints in Redis.
 *
 * <p>Prevents split-brain / stale-node writes by rejecting any checkpoint whose
 * epoch is strictly less than the currently stored epoch for the same
 * (pipelineId, stage) pair.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FencedCheckpointService {

    private static final String KEY_PREFIX = "checkpoint:fenced:";
    private static final String FIELD_OFFSET = "offset";
    private static final String FIELD_EPOCH = "epoch";

    private final StringRedisTemplate redisTemplate;

    /**
     * Persists a checkpoint if and only if {@code epoch >= currentStoredEpoch}.
     *
     * @param pipelineId pipeline identifier
     * @param stage      execution stage name (e.g. table name or CDC stage)
     * @param offset     committed offset
     * @param epoch      fencing epoch of the writer
     * @throws IllegalStateException if {@code epoch < currentStoredEpoch}
     */
    public void saveCheckpoint(UUID pipelineId, String stage, long offset, long epoch) {
        String key = buildKey(pipelineId, stage);
        HashOperations<String, Object, Object> hashOps = redisTemplate.opsForHash();

        Object storedEpochObj = hashOps.get(key, FIELD_EPOCH);
        if (storedEpochObj != null) {
            long currentStoredEpoch = Long.parseLong(storedEpochObj.toString());
            if (epoch < currentStoredEpoch) {
                throw new IllegalStateException(String.format(
                        "Stale epoch %d rejected for pipeline %s stage %s; current stored epoch is %d",
                        epoch, pipelineId, stage, currentStoredEpoch));
            }
        }

        hashOps.putAll(key, Map.of(
                FIELD_OFFSET, String.valueOf(offset),
                FIELD_EPOCH, String.valueOf(epoch)
        ));
        log.debug("Saved fenced checkpoint: pipeline={}, stage={}, offset={}, epoch={}",
                pipelineId, stage, offset, epoch);
    }

    /**
     * Loads the last committed offset for resume on failover.
     *
     * @param pipelineId pipeline identifier
     * @param stage      execution stage name
     * @return the last committed offset, or empty if no checkpoint exists
     */
    public Optional<Long> loadCheckpoint(UUID pipelineId, String stage) {
        String key = buildKey(pipelineId, stage);
        Object offsetObj = redisTemplate.opsForHash().get(key, FIELD_OFFSET);
        if (offsetObj == null) {
            return Optional.empty();
        }
        return Optional.of(Long.parseLong(offsetObj.toString()));
    }

    /**
     * Clears all fenced checkpoints for a pipeline (e.g. on undeploy).
     *
     * @param pipelineId pipeline identifier
     */
    public void clearCheckpoints(UUID pipelineId) {
        String pattern = KEY_PREFIX + pipelineId + ":*";
        Set<String> keys = redisTemplate.keys(pattern);
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
            log.info("Cleared {} fenced checkpoint(s) for pipeline {}", keys.size(), pipelineId);
        }
    }

    private String buildKey(UUID pipelineId, String stage) {
        return KEY_PREFIX + pipelineId + ":" + stage;
    }
}
