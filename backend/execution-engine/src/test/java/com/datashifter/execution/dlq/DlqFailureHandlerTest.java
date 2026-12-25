package com.datashifter.execution.dlq;

import com.datashifter.common.models.Pipeline;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class DlqFailureHandlerTest {

    @Mock
    private DlqPublisher dlqPublisher;

    @InjectMocks
    private DlqFailureHandler dlqFailureHandler;

    private DlqEventMessage sampleEvent;

    @BeforeEach
    void setUp() {
        sampleEvent = DlqEventMessage.builder()
                .pipelineId("pipe-1")
                .executionLogId("exec-1")
                .sourceTable("src_users")
                .targetTable("tgt_users")
                .chunkNumber(1L)
                .rowNumber(42L)
                .errorType("WRITE_FAILED")
                .errorMessage("Constraint violation")
                .sourceRecord("{\"id\":42}")
                .timestamp(Instant.now())
                .build();
    }

    @Test
    void publishesWhenBothIgnoreExceptionsAndDlqEnabledAreTrue() {
        Pipeline pipeline = new Pipeline();
        pipeline.setId("pipe-1");
        pipeline.setIgnoreExceptions(true);
        pipeline.setDlqEnabled(true);

        dlqFailureHandler.handleFailure(pipeline, sampleEvent);

        verify(dlqPublisher).publish(sampleEvent);
    }

    @Test
    void doesNotPublishWhenIgnoreExceptionsIsFalse() {
        Pipeline pipeline = new Pipeline();
        pipeline.setId("pipe-1");
        pipeline.setIgnoreExceptions(false);
        pipeline.setDlqEnabled(true);

        dlqFailureHandler.handleFailure(pipeline, sampleEvent);

        verify(dlqPublisher, never()).publish(sampleEvent);
    }

    @Test
    void doesNotPublishWhenDlqEnabledIsFalse() {
        Pipeline pipeline = new Pipeline();
        pipeline.setId("pipe-1");
        pipeline.setIgnoreExceptions(true);
        pipeline.setDlqEnabled(false);

        dlqFailureHandler.handleFailure(pipeline, sampleEvent);

        verify(dlqPublisher, never()).publish(sampleEvent);
    }
}
