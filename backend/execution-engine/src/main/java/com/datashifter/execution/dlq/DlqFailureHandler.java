package com.datashifter.execution.dlq;

import com.datashifter.common.models.Pipeline;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Handles routing of failed records to the Dead Letter Queue (DLQ)
 * when both {@code ignoreExceptions} and {@code dlqEnabled} are enabled on the pipeline.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DlqFailureHandler {

    private final DlqPublisher dlqPublisher;

    /**
     * Publishes the failure event to {@link DlqPublisher} only if both
     * {@code pipeline.getIgnoreExceptions()} and {@code pipeline.getDlqEnabled()} are {@code true}.
     *
     * @param pipeline the pipeline configuration
     * @param event    the DLQ event to publish
     */
    public void handleFailure(Pipeline pipeline, DlqEventMessage event) {
        if (pipeline == null || event == null) {
            return;
        }
        if (Boolean.TRUE.equals(pipeline.getIgnoreExceptions())
                && Boolean.TRUE.equals(pipeline.getDlqEnabled())) {
            dlqPublisher.publish(event);
        }
    }
}
