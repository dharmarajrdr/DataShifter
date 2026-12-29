package com.datashifter.pipeline.services.implementations;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import com.datashifter.common.enums.DlqStatus;
import com.datashifter.common.models.DlqEvent;
import com.datashifter.pipeline.repositories.DlqEventRepository;
import com.datashifter.pipeline.repositories.PipelineRepository;
import com.datashifter.pipeline.services.interfaces.DlqService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class DlqServiceImpl implements DlqService {

    private static final String DLQ_REPLAY_TOPIC = "datashifter.dlq.replay";
    private static final String DLQ_REPLAY_ACTIVE_KEY_PREFIX = "dlq:replay:active:";
    private static final String EXECUTION_ENGINE_REPLAY_URL = "http://execution-engine:8084/api/v1/internal/dlq/replay";

    private final DlqEventRepository dlqEventRepository;
    private final PipelineRepository pipelineRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final StringRedisTemplate stringRedisTemplate;
    private RestTemplate restTemplate = new RestTemplate();

    @Value("${datashifter.dlq.sync-threshold:50}")
    private int syncThreshold = 50;

    @KafkaListener( topics = "datashifter.dlq", groupId = "pipeline-service-dlq",
        properties = {
                "spring.json.use.type.headers=false",
                "spring.json.value.default.type=java.util.LinkedHashMap"
        }
    )
    @Transactional
    public void consumeDlqEvent(Map<String, Object> payload) {
        if (payload == null || payload.get("pipelineId") == null) {
            return;
        }
        String pipelineId = String.valueOf(payload.get("pipelineId"));
        int ttlHours = pipelineRepository.findById(pipelineId)
                .map(p -> p.getDlqTtlHours() != null && p.getDlqTtlHours() > 0 ? p.getDlqTtlHours() : 168)
                .orElse(168);

        String errorMessage = payload.get("errorMessage") != null ? String.valueOf(payload.get("errorMessage")) : null;

        DlqEvent event = DlqEvent.builder()
                .pipelineId(pipelineId)
                .executionId(payload.get("executionLogId") != null ? String.valueOf(payload.get("executionLogId")) : null)
                .errorId(payload.get("errorId") != null ? String.valueOf(payload.get("errorId")) : null)
                .sourceTable(payload.get("sourceTable") != null ? String.valueOf(payload.get("sourceTable")) : null)
                .targetTable(payload.get("targetTable") != null ? String.valueOf(payload.get("targetTable")) : null)
                .payloadJson(payload.get("sourceRecord") != null ? String.valueOf(payload.get("sourceRecord")) : null)
                .errorMessage(errorMessage)
                .errorType(payload.get("errorType") != null
                        ? String.valueOf(payload.get("errorType"))
                        : com.datashifter.common.util.ErrorTypeResolver.resolveErrorType(errorMessage).name())
                .status(DlqStatus.PENDING)
                .retryCount(0)
                .createdAt(Instant.now())
                .expiresAt(Instant.now().plus(ttlHours, ChronoUnit.HOURS))
                .build();

        dlqEventRepository.save(event);
        log.debug("Persisted DLQ event for pipeline={}, targetTable={}", pipelineId, event.getTargetTable());
    }

    @Override
    @Transactional(readOnly = true)
    public List<DlqEvent> listEvents(String pipelineId) {
        return dlqEventRepository.findByPipelineIdOrderByCreatedAtDesc(pipelineId);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<DlqEvent> listEvents(String pipelineId, int page, int size, DlqStatus status) {
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 100)));
        if (status != null) {
            return dlqEventRepository.findByPipelineIdAndStatusOrderByCreatedAtDesc(pipelineId, status, pageable);
        }
        return dlqEventRepository.findByPipelineIdAndStatusNotInOrderByCreatedAtDesc(
                pipelineId, List.of(DlqStatus.DISCARDED, DlqStatus.EXPIRED), pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getCounts(String pipelineId) {
        List<Object[]> rows = dlqEventRepository.countGroupedByStatus(
                pipelineId, List.of(DlqStatus.DISCARDED, DlqStatus.EXPIRED));
        long pending = 0L;
        long succeeded = 0L;
        long failed = 0L;
        long total = 0L;
        for (Object[] row : rows) {
            DlqStatus status = (DlqStatus) row[0];
            long count = ((Number) row[1]).longValue();
            total += count;
            if (status == DlqStatus.PENDING) {
                pending = count;
            } else if (status == DlqStatus.REPROCESSED) {
                succeeded = count;
            } else if (status == DlqStatus.FAILED) {
                failed = count;
            }
        }
        String activeQueued = stringRedisTemplate.opsForValue().get(DLQ_REPLAY_ACTIVE_KEY_PREFIX + pipelineId);
        boolean replaying = activeQueued != null;
        long replayQueuedCount = 0L;
        if (activeQueued != null) {
            try {
                replayQueuedCount = Long.parseLong(activeQueued);
            } catch (NumberFormatException ignored) {
                replayQueuedCount = 0L;
            }
        }
        return Map.of(
                "ALL", total,
                "PENDING", pending,
                "SUCCEEDED", succeeded,
                "FAILED", failed,
                "replaying", replaying,
                "replayQueuedCount", replayQueuedCount
        );
    }

    @Override
    @Transactional
    public Map<String, Object> reprocessEvents(String pipelineId, List<UUID> eventIds) {
        List<DlqEvent> candidates = (eventIds == null || eventIds.isEmpty())
                ? dlqEventRepository.findByPipelineIdOrderByCreatedAtDesc(pipelineId)
                : dlqEventRepository.findAllById(eventIds);

        List<DlqEvent> toReprocess = candidates.stream()
                .filter(e -> pipelineId.equals(e.getPipelineId())
                        && (e.getStatus() == DlqStatus.PENDING || e.getStatus() == DlqStatus.FAILED))
                .toList();

        if (toReprocess.isEmpty()) {
            return Map.of("reprocessedCount", 0, "mode", "SYNC", "totalQueued", 0);
        }

        List<UUID> targetIds = toReprocess.stream().map(DlqEvent::getId).toList();

        if (toReprocess.size() < syncThreshold) {
            Set<UUID> succeededIds = new HashSet<>();
            String syncError = null;
            try {
                @SuppressWarnings("unchecked")
                Map<String, Object> response = restTemplate.postForObject(
                        EXECUTION_ENGINE_REPLAY_URL,
                        Map.of("pipelineId", pipelineId, "eventIds", targetIds),
                        Map.class);
                if (response != null && response.get("succeededIds") instanceof Collection<?> ids) {
                    for (Object id : ids) {
                        if (id != null) {
                            succeededIds.add(UUID.fromString(String.valueOf(id)));
                        }
                    }
                }
            } catch (Exception ex) {
                syncError = ex.getMessage() != null ? ex.getMessage() : "Sync DLQ replay failed";
                log.warn("Sync DLQ replay failed for pipeline {}: {}", pipelineId, syncError);
            }

            int reprocessedCount = 0;
            for (DlqEvent event : toReprocess) {
                event.setRetryCount(event.getRetryCount() + 1);
                if (succeededIds.contains(event.getId())) {
                    event.setStatus(DlqStatus.REPROCESSED);
                    reprocessedCount++;
                } else {
                    event.setStatus(DlqStatus.FAILED);
                }
            }

            dlqEventRepository.saveAll(toReprocess);
            log.info("Sync reprocessed {}/{} DLQ events for pipeline {}", reprocessedCount, toReprocess.size(), pipelineId);
            return Map.of("reprocessedCount", reprocessedCount, "mode", "SYNC", "totalQueued", 0);
        }

        stringRedisTemplate.opsForValue().set(
                DLQ_REPLAY_ACTIVE_KEY_PREFIX + pipelineId,
                String.valueOf(toReprocess.size()),
                Duration.ofMinutes(30));
        List<Map<String, Object>> asyncEvents = toReprocess.stream()
                .map(e -> Map.<String, Object>of(
                        "id", e.getId(),
                        "targetTable", e.getTargetTable() != null ? e.getTargetTable() : "",
                        "payloadJson", e.getPayloadJson() != null ? e.getPayloadJson() : ""))
                .toList();
        kafkaTemplate.send(DLQ_REPLAY_TOPIC, pipelineId, Map.of("pipelineId", pipelineId, "events", asyncEvents));
        log.info("Queued {} DLQ events for async replay on pipeline {}", toReprocess.size(), pipelineId);
        return Map.of("reprocessedCount", 0, "mode", "ASYNC", "totalQueued", toReprocess.size());
    }

    @Override
    @Transactional
    public void clearEvents(String pipelineId) {
        dlqEventRepository.deleteByPipelineId(pipelineId);
        log.info("Cleared all DLQ events for pipeline {}", pipelineId);
    }

    @Override
    @Transactional
    public DlqEvent discardEvent(String pipelineId, UUID eventId) {
        DlqEvent event = dlqEventRepository.findById(eventId)
                .orElseThrow(() -> new IllegalArgumentException("DLQ event not found: " + eventId));

        if (!pipelineId.equals(event.getPipelineId())) {
            throw new IllegalArgumentException("DLQ event " + eventId + " does not belong to pipeline " + pipelineId);
        }

        event.setStatus(DlqStatus.DISCARDED);
        DlqEvent saved = dlqEventRepository.save(event);
        log.info("Discarded DLQ event {} for pipeline {}", eventId, pipelineId);
        return saved;
    }
}
