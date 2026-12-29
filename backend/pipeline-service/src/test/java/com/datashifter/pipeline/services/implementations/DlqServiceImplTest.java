package com.datashifter.pipeline.services.implementations;

import com.datashifter.common.enums.DlqStatus;
import com.datashifter.common.models.DlqEvent;
import com.datashifter.pipeline.repositories.DlqEventRepository;
import com.datashifter.pipeline.repositories.PipelineRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DlqServiceImplTest {

    @Mock
    private DlqEventRepository dlqEventRepository;

    @Mock
    private PipelineRepository pipelineRepository;

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Mock
    private RestTemplate restTemplate;

    @InjectMocks
    private DlqServiceImpl dlqService;

    @InjectMocks
    private DlqTtlCleanupJob dlqTtlCleanupJob;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(dlqService, "syncThreshold", 50);
        ReflectionTestUtils.setField(dlqService, "restTemplate", restTemplate);
    }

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
    void reprocessEvents_onlyPendingReprocessed_reprocessedSkipped() {
        String pipelineId = "pipe-1";
        DlqEvent pending = DlqEvent.builder()
                .id(UUID.randomUUID())
                .pipelineId(pipelineId)
                .status(DlqStatus.PENDING)
                .retryCount(0)
                .build();
        DlqEvent alreadyReprocessed = DlqEvent.builder()
                .id(UUID.randomUUID())
                .pipelineId(pipelineId)
                .status(DlqStatus.REPROCESSED)
                .retryCount(1)
                .build();
        DlqEvent discarded = DlqEvent.builder()
                .id(UUID.randomUUID())
                .pipelineId(pipelineId)
                .status(DlqStatus.DISCARDED)
                .retryCount(0)
                .build();
        when(dlqEventRepository.findByPipelineIdOrderByCreatedAtDesc(pipelineId))
                .thenReturn(List.of(pending, alreadyReprocessed, discarded));
        when(restTemplate.postForObject(
                eq("http://execution-engine:8084/api/v1/internal/dlq/replay"),
                any(),
                eq(Map.class)))
                .thenReturn(Map.of("succeededIds", List.of(pending.getId().toString())));

        Map<String, Object> result = dlqService.reprocessEvents(pipelineId, null);

        assertEquals(1, result.get("reprocessedCount"));
        assertEquals("SYNC", result.get("mode"));
        assertEquals(0, result.get("totalQueued"));
        assertEquals(DlqStatus.REPROCESSED, pending.getStatus());
        assertEquals(1, pending.getRetryCount());
        assertEquals(DlqStatus.REPROCESSED, alreadyReprocessed.getStatus());
        assertEquals(1, alreadyReprocessed.getRetryCount());
        assertEquals(DlqStatus.DISCARDED, discarded.getStatus());
        verify(dlqEventRepository).saveAll(List.of(pending));
    }

    @Test
    void reprocessEvents_belowSyncThreshold_marksOnlySucceededAsReprocessed() {
        String pipelineId = "pipe-1";
        UUID succeededId = UUID.randomUUID();
        UUID failedId = UUID.randomUUID();
        DlqEvent e1 = DlqEvent.builder().id(succeededId).pipelineId(pipelineId).status(DlqStatus.PENDING).retryCount(0).build();
        DlqEvent e2 = DlqEvent.builder().id(failedId).pipelineId(pipelineId).status(DlqStatus.PENDING).retryCount(1).build();
        when(dlqEventRepository.findAllById(List.of(succeededId, failedId))).thenReturn(List.of(e1, e2));
        when(restTemplate.postForObject(
                eq("http://execution-engine:8084/api/v1/internal/dlq/replay"),
                any(),
                eq(Map.class)))
                .thenReturn(Map.of("succeededIds", List.of(succeededId.toString())));

        Map<String, Object> result = dlqService.reprocessEvents(pipelineId, List.of(succeededId, failedId));

        assertEquals(1, result.get("reprocessedCount"));
        assertEquals("SYNC", result.get("mode"));
        assertEquals(0, result.get("totalQueued"));
        assertEquals(DlqStatus.REPROCESSED, e1.getStatus());
        assertEquals(1, e1.getRetryCount());
        assertEquals(DlqStatus.PENDING, e2.getStatus());
        assertEquals(2, e2.getRetryCount());
        verify(dlqEventRepository).saveAll(List.of(e1, e2));
        verifyNoInteractions(kafkaTemplate);
    }

    @Test
    void reprocessEvents_atOrAboveSyncThreshold_publishesToKafkaAsync() {
        String pipelineId = "pipe-1";
        ReflectionTestUtils.setField(dlqService, "syncThreshold", 2);
        UUID id1 = UUID.randomUUID();
        UUID id2 = UUID.randomUUID();
        DlqEvent e1 = DlqEvent.builder().id(id1).pipelineId(pipelineId).status(DlqStatus.PENDING).retryCount(0).build();
        DlqEvent e2 = DlqEvent.builder().id(id2).pipelineId(pipelineId).status(DlqStatus.PENDING).retryCount(0).build();
        when(dlqEventRepository.findAllById(List.of(id1, id2))).thenReturn(List.of(e1, e2));

        Map<String, Object> result = dlqService.reprocessEvents(pipelineId, List.of(id1, id2));

        assertEquals(0, result.get("reprocessedCount"));
        assertEquals("ASYNC", result.get("mode"));
        assertEquals(2, result.get("totalQueued"));
        verify(kafkaTemplate).send(eq("datashifter.dlq.replay"), eq(pipelineId), any());
        verifyNoInteractions(restTemplate);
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
