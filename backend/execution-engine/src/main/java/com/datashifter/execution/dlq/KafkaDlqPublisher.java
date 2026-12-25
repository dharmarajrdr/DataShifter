package com.datashifter.execution.dlq;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Kafka-backed {@link DlqPublisher} that sends failed record events to {@code datashifter.dlq}
 * partitioned/keyed by {@code pipelineId}.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class KafkaDlqPublisher implements DlqPublisher {

    public static final String DLQ_TOPIC = "datashifter.dlq";

    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Override
    public void publish(DlqEventMessage event) {
        if (event == null) {
            log.warn("Attempted to publish null DlqEventMessage; skipping.");
            return;
        }
        kafkaTemplate.send(DLQ_TOPIC, event.getPipelineId(), event);
        log.debug("Published DLQ event for pipeline={}, table={} -> {}, chunk={}, row={}",
                event.getPipelineId(), event.getSourceTable(), event.getTargetTable(),
                event.getChunkNumber(), event.getRowNumber());
    }
}
