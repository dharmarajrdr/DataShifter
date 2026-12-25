package com.datashifter.execution.dlq;

/**
 * Abstraction for publishing failed record events to a Dead Letter Queue (DLQ).
 */
public interface DlqPublisher {

    /**
     * Publishes a DLQ event message.
     *
     * @param event the DLQ event payload
     */
    void publish(DlqEventMessage event);
}
