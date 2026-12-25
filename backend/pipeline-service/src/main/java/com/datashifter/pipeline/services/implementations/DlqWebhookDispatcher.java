package com.datashifter.pipeline.services.implementations;

import com.datashifter.common.client.NotifyHubClient;
import com.datashifter.common.models.DlqEvent;
import com.datashifter.common.models.Pipeline;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Dispatches DLQ event notifications to the configured NotifyHub webhook channel
 * when {@code dlqWebhookChannelId} is set on the pipeline.
 */
@Component
@Slf4j
public class DlqWebhookDispatcher {

    private final NotifyHubClient notifyHubClient;

    @Autowired
    public DlqWebhookDispatcher(@Autowired(required = false) NotifyHubClient notifyHubClient) {
        this.notifyHubClient = notifyHubClient;
    }

    public void dispatch(Pipeline pipeline, DlqEvent event) {
        if (pipeline == null || event == null) {
            return;
        }
        String channelId = pipeline.getDlqWebhookChannelId();
        if (channelId == null || channelId.isBlank()) {
            return;
        }
        if (notifyHubClient == null) {
            log.warn("NotifyHubClient not available; skipping DLQ webhook dispatch for pipeline {}", pipeline.getId());
            return;
        }

        String orgId = pipeline.getCreatedBy() != null && pipeline.getCreatedBy().getOrganization() != null
                ? pipeline.getCreatedBy().getOrganization().getId()
                : null;

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("channelId", channelId);
        metadata.put("dlqEventId", event.getId() != null ? event.getId().toString() : null);
        metadata.put("sourceTable", event.getSourceTable());
        metadata.put("targetTable", event.getTargetTable());
        metadata.put("executionId", event.getExecutionId());

        notifyHubClient.sendNotification(
                orgId,
                pipeline.getId(),
                pipeline.getName(),
                "dlq-event-alert",
                "HIGH",
                event.getErrorMessage(),
                metadata
        );
        log.info("Dispatched DLQ webhook notification for event {} on pipeline {} via channel {}",
                event.getId(), pipeline.getId(), channelId);
    }
}
