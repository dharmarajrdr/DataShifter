package com.datashifter.pipeline.services.implementations;

import com.datashifter.common.enums.DlqStatus;
import com.datashifter.common.models.DlqEvent;
import com.datashifter.pipeline.repositories.DlqEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DlqServiceImplTest {

    @Mock
    private DlqEventRepository dlqEventRepository;

    @InjectMocks
    private DlqServiceImpl dlqService;

    @InjectMocks
    private DlqTtlCleanupJob dlqTtlCleanupJob;

    @Test
    void listEvents_returnsEventsForPipeline() {
        String pipelineId = "pipe-1";
        DlqEvent event = DlqEvent.builder()
                .id(UUID.randomUUID())
                .pipelineId(pipelineId)
                .status(DlqStatus.PENDING)
                .build();
        when(dlqEventRepository.findByPipelineIdOrderByCreatedAtDesc(pipelineId)).thenReturn(List.of(event));

        List<DlqEvent> result = dlqService.listEvents(pipelineId);

        assertEquals(1, result.size());
        assertEquals(event.getId(), result.get(0).getId());
        verify(dlqEventRepository).findByPipelineIdOrderByCreatedAtDesc(pipelineId);
    }

    @Test
    void reprocessEvents_allPending_incrementsRetryAndMarksReprocessed() {
        String pipelineId = "pipe-1";
        DlqEvent pending = DlqEvent.builder()
                .id(UUID.randomUUID())
                .pipelineId(pipelineId)
                .status(DlqStatus.PENDING)
                .retryCount(0)
                .build();
        DlqEvent discarded = DlqEvent.builder()
                .id(UUID.randomUUID())
                .pipelineId(pipelineId)
                .status(DlqStatus.DISCARDED)
                .retryCount(0)
                .build();
        when(dlqEventRepository.findByPipelineIdOrderByCreatedAtDesc(pipelineId))
                .thenReturn(List.of(pending, discarded));

        int count = dlqService.reprocessEvents(pipelineId, null);

        assertEquals(1, count);
        assertEquals(DlqStatus.REPROCESSED, pending.getStatus());
        assertEquals(1, pending.getRetryCount());
        assertEquals(DlqStatus.DISCARDED, discarded.getStatus());
        verify(dlqEventRepository).saveAll(List.of(pending));
    }

    @Test
    void reprocessEvents_selectedIds_reprocessesOnlyMatchingPending() {
        String pipelineId = "pipe-1";
        UUID id1 = UUID.randomUUID();
        UUID id2 = UUID.randomUUID();
        DlqEvent e1 = DlqEvent.builder().id(id1).pipelineId(pipelineId).status(DlqStatus.PENDING).retryCount(1).build();
        DlqEvent e2 = DlqEvent.builder().id(id2).pipelineId("other-pipe").status(DlqStatus.PENDING).retryCount(0).build();
        when(dlqEventRepository.findAllById(List.of(id1, id2))).thenReturn(List.of(e1, e2));

        int count = dlqService.reprocessEvents(pipelineId, List.of(id1, id2));

        assertEquals(1, count);
        assertEquals(DlqStatus.REPROCESSED, e1.getStatus());
        assertEquals(2, e1.getRetryCount());
        assertEquals(DlqStatus.PENDING, e2.getStatus());
        verify(dlqEventRepository).saveAll(List.of(e1));
    }

    @Test
    void discardEvent_marksAsDiscarded() {
        String pipelineId = "pipe-1";
        UUID eventId = UUID.randomUUID();
        DlqEvent event = DlqEvent.builder()
                .id(eventId)
                .pipelineId(pipelineId)
                .status(DlqStatus.PENDING)
                .build();
        when(dlqEventRepository.findById(eventId)).thenReturn(Optional.of(event));
        when(dlqEventRepository.save(event)).thenReturn(event);

        DlqEvent result = dlqService.discardEvent(pipelineId, eventId);

        assertEquals(DlqStatus.DISCARDED, result.getStatus());
        verify(dlqEventRepository).save(event);
    }

    @Test
    void discardEvent_wrongPipeline_throwsException() {
        UUID eventId = UUID.randomUUID();
        DlqEvent event = DlqEvent.builder()
                .id(eventId)
                .pipelineId("other-pipe")
                .status(DlqStatus.PENDING)
                .build();
        when(dlqEventRepository.findById(eventId)).thenReturn(Optional.of(event));

        assertThrows(IllegalArgumentException.class, () -> dlqService.discardEvent("pipe-1", eventId));
        verify(dlqEventRepository, never()).save(any());
    }

    @Test
    void clearEvents_deletesAllForPipeline() {
        String pipelineId = "pipe-1";

        dlqService.clearEvents(pipelineId);

        verify(dlqEventRepository).deleteByPipelineId(pipelineId);
    }

    @Test
    void cleanupExpiredEvents_deletesBeforeNow() {
        dlqTtlCleanupJob.cleanupExpiredEvents();

        verify(dlqEventRepository).deleteByExpiresAtBefore(any(Instant.class));
    }
}
