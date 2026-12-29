package com.datashifter.execution.dlq;

import com.datashifter.adapter.sdk.AdapterConfig;
import com.datashifter.adapter.sdk.DataWriter;
import com.datashifter.adapter.sdk.WriteMode;
import com.datashifter.adapter.sdk.WriteResult;
import com.datashifter.common.enums.DlqStatus;
import com.datashifter.common.models.DlqEvent;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.models.PipelineTable;
import com.datashifter.common.models.TargetTableMapping;
import com.datashifter.execution.adapters.AdapterExecutionBridge;
import com.datashifter.execution.adapters.AdapterExecutionManager;
import com.datashifter.execution.repositories.ExecutionConnectionRepository;
import com.datashifter.execution.repositories.ExecutionDlqEventRepository;
import com.datashifter.execution.repositories.ExecutionPipelineRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DlqReplayServiceTest {

    @Mock
    private ExecutionPipelineRepository pipelineRepository;
    @Mock
    private ExecutionConnectionRepository connectionRepository;
    @Mock
    private ExecutionDlqEventRepository dlqEventRepository;
    @Mock
    private AdapterExecutionManager adapterExecutionManager;
    @Mock
    private AdapterExecutionBridge adapterExecutionBridge;
    @Mock
    private org.springframework.data.redis.core.StringRedisTemplate stringRedisTemplate;

    private ObjectMapper objectMapper;
    private DlqReplayService dlqReplayService;
    private Pipeline pipeline;
    private DataWriter mockWriter;
    private AdapterConfig adapterConfig;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        dlqReplayService = new DlqReplayService(
                pipelineRepository,
                connectionRepository,
                dlqEventRepository,
                adapterExecutionManager,
                adapterExecutionBridge,
                objectMapper,
                stringRedisTemplate
        );

        TargetTableMapping ttm = new TargetTableMapping();
        ttm.setTargetTable("users_target");
        ttm.setWriteMode(com.datashifter.common.enums.WriteMode.UPSERT);

        PipelineTable pt = new PipelineTable();
        pt.setTargetTableMappings(Set.of(ttm));

        pipeline = new Pipeline();
        pipeline.setId("pipe-1");
        pipeline.setTargetAdapterId("postgres");
        pipeline.setTargetConfig("{}");
        pipeline.setPipelineTables(Set.of(pt));

        adapterConfig = new AdapterConfig();
        mockWriter = mock(DataWriter.class);

        when(pipelineRepository.findByIdWithFullGraph("pipe-1")).thenReturn(Optional.of(pipeline));
        when(adapterExecutionManager.parseConfig("{}")).thenReturn(adapterConfig);
        when(adapterExecutionManager.getWriter("postgres", adapterConfig)).thenReturn(mockWriter);
    }

    @Test
    void replay_successfulTargetWrite_addsEventIdToSucceededIds() throws Exception {
        UUID eventId = UUID.randomUUID();
        DlqReplayService.ReplayRequest request = DlqReplayService.ReplayRequest.builder()
                .pipelineId("pipe-1")
                .events(List.of(DlqReplayService.ReplayEventItem.builder()
                        .id(eventId)
                        .targetTable("users_target")
                        .payloadJson("{\"id\":1,\"name\":\"Alice\"}")
                        .build()))
                .build();

        WriteResult successResult = WriteResult.builder()
                .totalRecords(1)
                .successCount(1)
                .failureCount(0)
                .build();

        when(adapterExecutionBridge.writeBatch(
                eq(mockWriter), eq(adapterConfig), eq("users_target"), anyList(), eq(WriteMode.UPSERT), eq(null)))
                .thenReturn(successResult);

        DlqReplayService.ReplayResponse response = dlqReplayService.replay(request);

        assertThat(response.getSucceededIds()).containsExactly(eventId);
        assertThat(response.getFailed()).isEmpty();
    }

    @Test
    void replay_failedTargetWrite_recordsFailureAndExcludesFromSucceededIds() throws Exception {
        UUID eventId = UUID.randomUUID();
        DlqReplayService.ReplayRequest request = DlqReplayService.ReplayRequest.builder()
                .pipelineId("pipe-1")
                .events(List.of(DlqReplayService.ReplayEventItem.builder()
                        .id(eventId)
                        .targetTable("users_target")
                        .payloadJson("{\"id\":2,\"name\":\"Bob\"}")
                        .build()))
                .build();

        when(adapterExecutionBridge.writeBatch(
                eq(mockWriter), eq(adapterConfig), eq("users_target"), anyList(), eq(WriteMode.UPSERT), eq(null)))
                .thenThrow(new RuntimeException("Constraint violation"));

        DlqReplayService.ReplayResponse response = dlqReplayService.replay(request);

        assertThat(response.getSucceededIds()).isEmpty();
        assertThat(response.getFailed()).hasSize(1);
        assertThat(response.getFailed().get(0).getId()).isEqualTo(eventId);
        assertThat(response.getFailed().get(0).getErrorMessage()).contains("Constraint violation");
    }

    @Test
    void onReplayBatch_updatesDlqEventsForSuccessAndFailure() throws Exception {
        UUID successId = UUID.randomUUID();
        UUID failId = UUID.randomUUID();

        DlqEvent successEvent = DlqEvent.builder()
                .id(successId)
                .pipelineId("pipe-1")
                .status(DlqStatus.PENDING)
                .retryCount(1)
                .build();
        DlqEvent failEvent = DlqEvent.builder()
                .id(failId)
                .pipelineId("pipe-1")
                .status(DlqStatus.PENDING)
                .retryCount(0)
                .build();

        when(dlqEventRepository.findById(successId)).thenReturn(Optional.of(successEvent));
        when(dlqEventRepository.findById(failId)).thenReturn(Optional.of(failEvent));

        when(adapterExecutionBridge.writeBatch(
                eq(mockWriter), eq(adapterConfig), eq("users_target"), anyList(), eq(WriteMode.UPSERT), eq(null)))
                .thenReturn(WriteResult.builder().totalRecords(1).successCount(1).failureCount(0).build())
                .thenThrow(new RuntimeException("DB timeout"));

        DlqReplayService.ReplayRequest request = DlqReplayService.ReplayRequest.builder()
                .pipelineId("pipe-1")
                .events(List.of(
                        DlqReplayService.ReplayEventItem.builder()
                                .id(successId).targetTable("users_target").payloadJson("{\"id\":1}").build(),
                        DlqReplayService.ReplayEventItem.builder()
                                .id(failId).targetTable("users_target").payloadJson("{\"id\":2}").build()
                ))
                .build();

        dlqReplayService.onReplayBatch(objectMapper.convertValue(
                request, new com.fasterxml.jackson.core.type.TypeReference<java.util.Map<String, Object>>() {}));

        assertThat(successEvent.getStatus()).isEqualTo(DlqStatus.REPROCESSED);
        assertThat(successEvent.getRetryCount()).isEqualTo(2);
        verify(dlqEventRepository).save(successEvent);

        assertThat(failEvent.getStatus()).isEqualTo(DlqStatus.PENDING);
        assertThat(failEvent.getRetryCount()).isEqualTo(1);
        assertThat(failEvent.getErrorMessage()).contains("DB timeout");
        verify(dlqEventRepository).save(failEvent);
    }
}
