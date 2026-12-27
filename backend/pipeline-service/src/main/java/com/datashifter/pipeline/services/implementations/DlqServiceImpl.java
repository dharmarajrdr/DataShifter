package com.datashifter.pipeline.services.implementations;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    private final DlqEventRepository dlqEventRepository;
    private final PipelineRepository pipelineRepository;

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
    @Transactional
    public int reprocessEvents(String pipelineId, List<UUID> eventIds) {
        List<DlqEvent> candidates = (eventIds == null || eventIds.isEmpty())
                ? dlqEventRepository.findByPipelineIdOrderByCreatedAtDesc(pipelineId)
                : dlqEventRepository.findAllById(eventIds);

        List<DlqEvent> toReprocess = candidates.stream()
                .filter(e -> pipelineId.equals(e.getPipelineId()) && e.getStatus() == DlqStatus.PENDING)
                .toList();

        for (DlqEvent event : toReprocess) {
            event.setRetryCount(event.getRetryCount() + 1);
            event.setStatus(DlqStatus.REPROCESSED);
        }

        if (!toReprocess.isEmpty()) {
            dlqEventRepository.saveAll(toReprocess);
            log.info("Reprocessed {} DLQ events for pipeline {}", toReprocess.size(), pipelineId);
        }

        return toReprocess.size();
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
