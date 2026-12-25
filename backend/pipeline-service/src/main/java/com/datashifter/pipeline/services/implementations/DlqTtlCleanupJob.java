package com.datashifter.pipeline.services.implementations;

import com.datashifter.pipeline.repositories.DlqEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Scheduled job that removes expired DLQ events based on their {@code expiresAt} timestamp.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DlqTtlCleanupJob {

    private final DlqEventRepository dlqEventRepository;

    @Scheduled(fixedDelayString = "${datashifter.dlq.cleanup-interval-ms:3600000}")
    @Transactional
    public void cleanupExpiredEvents() {
        Instant now = Instant.now();
        dlqEventRepository.deleteByExpiresAtBefore(now);
        log.debug("Executed DLQ TTL cleanup for events expiring before {}", now);
    }
}
