package com.datashifter.pipeline.services.implementations;

import com.datashifter.common.enums.DlqStatus;
import com.datashifter.common.models.DlqEvent;
import com.datashifter.pipeline.repositories.DlqEventRepository;
import com.datashifter.pipeline.services.interfaces.DlqService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class DlqServiceImpl implements DlqService {

    private final DlqEventRepository dlqEventRepository;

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
