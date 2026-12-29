package com.datashifter.execution.services.implementations;

import com.datashifter.adapter.sdk.AdapterConfig;
import com.datashifter.adapter.sdk.DataReader;
import com.datashifter.adapter.sdk.DataRecord;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.models.ColumnMapping;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.models.PipelineTable;
import com.datashifter.common.models.TargetTableMapping;
import com.datashifter.connector.factories.ConnectorFactory;
import com.datashifter.execution.adapters.AdapterExecutionBridge;
import com.datashifter.execution.adapters.AdapterExecutionManager;
import com.datashifter.execution.checkpoint.CheckpointManager;
import com.datashifter.execution.checkpoint.FencedCheckpointService;
import com.datashifter.execution.consumers.CommandRegistry;
import com.datashifter.execution.contexts.ExecutionContext;
import com.datashifter.execution.contexts.ExecutionContext.ResolvedColumnMapping;
import com.datashifter.execution.contexts.ExecutionContext.TargetTableContext;
import com.datashifter.execution.parallel.ChunkSizeTuner;
import com.datashifter.execution.parallel.ParallelChunkProcessor;
import com.datashifter.execution.parallel.ParallelConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExecutionBatchRunnerTest {

    @Mock private ConnectorFactory connectorFactory;
    @Mock private CheckpointManager checkpointManager;
    @Mock private ColumnMapperService columnMapperService;
    @Mock private CommandRegistry commandRegistry;
    @Mock private ChunkSizeTuner chunkSizeTuner;
    @Mock private ParallelChunkProcessor parallelChunkProcessor;
    @Mock private ParallelConfig parallelConfig;
    @Mock private AdapterExecutionManager adapterExecutionManager;
    @Mock private AdapterExecutionBridge adapterExecutionBridge;
    @Mock private ExecutionCheckpointHelper checkpointHelper;
    @Mock private ExecutionErrorHandler errorHandler;
    @Mock private FencedCheckpointService fencedCheckpointService;

    @InjectMocks
    private ExecutionBatchRunner batchRunner;

    @Test
    void publishProgressCalledAndRowsProcessedMatchesErrorsWhenMaxErrorThresholdHitMidChunk() throws Exception {
        String pipelineId = UUID.randomUUID().toString();
        String ttmId = UUID.randomUUID().toString();

        Pipeline pipeline = new Pipeline();
        pipeline.setId(pipelineId);
        pipeline.setChunkSize(100);
        pipeline.setMaxErrorThreshold(1000);
        pipeline.setSourceAdapterId("postgres");
        pipeline.setSourceConfig("{}");
        pipeline.setTargetAdapterId("postgres");
        pipeline.setTargetConfig("{}");

        TargetTableMapping ttm = new TargetTableMapping();
        ttm.setId(ttmId);
        ttm.setTargetTable("target_users");
        ttm.setColumnMappings(Set.of(new ColumnMapping()));

        PipelineTable pt = new PipelineTable();
        pt.setSourceTable("source_users");
        pt.setTargetTableMappings(Set.of(ttm));
        pipeline.setPipelineTables(Set.of(pt));

        ExecutionContext ctx = ExecutionContext.builder()
                .pipelineId(pipelineId)
                .executionLogId(UUID.randomUUID().toString())
                .pipeline(pipeline)
                .targetTableContexts(Map.of(ttmId, TargetTableContext.builder()
                        .targetTable("target_users")
                        .columnMappings(List.of(ResolvedColumnMapping.builder().build()))
                        .build()))
                .build();

        when(checkpointManager.getTotalRowsFromCheckpoints(pipelineId)).thenReturn(0L);
        when(checkpointHelper.estimateTotalRows(eq(ctx), any())).thenReturn(1000L);
        when(fencedCheckpointService.loadCheckpoint(any(), eq("source_users"))).thenReturn(Optional.empty());
        when(parallelConfig.resolveWorkerCount(any())).thenReturn(1);

        AdapterConfig adapterConfig = new AdapterConfig(Map.of());
        when(adapterExecutionManager.parseConfig(any())).thenReturn(adapterConfig);
        DataReader dataReader = mock(DataReader.class);
        when(adapterExecutionManager.getReader(eq("postgres"), any())).thenReturn(dataReader);
        when(dataReader.readChunk(any(), eq("source_users"), eq("id"), any(), eq(100)))
                .thenReturn(List.of(mock(DataRecord.class)));

        List<Map<String, Object>> chunk = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            chunk.add(Map.of("id", i));
        }
        when(adapterExecutionBridge.fromDataRecords(any())).thenReturn(chunk);

        ColumnMapperService.BatchMappingResult mappingResult = mock(ColumnMapperService.BatchMappingResult.class);
        when(mappingResult.getTargetRecords()).thenReturn(List.of(Map.of("id", 1)));
        when(columnMapperService.mapBatch(any(), any())).thenReturn(mappingResult);

        com.datashifter.adapter.sdk.DataWriter dataWriter = mock(com.datashifter.adapter.sdk.DataWriter.class);
        when(adapterExecutionManager.getWriter(eq("postgres"), any())).thenReturn(dataWriter);
        com.datashifter.adapter.sdk.WriteResult sdkWriteResult = mock(com.datashifter.adapter.sdk.WriteResult.class);
        when(adapterExecutionBridge.writeBatch(eq(dataWriter), any(), eq("target_users"), any(), any(), any()))
                .thenReturn(sdkWriteResult);
        when(adapterExecutionBridge.toConnectorWriteResult(sdkWriteResult))
                .thenReturn(com.datashifter.connector.spi.interfaces.WriteResult.builder().successCount(100).build());

        AtomicInteger chunkCounter = new AtomicInteger(0);
        doAnswer(invocation -> {
            int current = chunkCounter.incrementAndGet();
            ctx.incrementErrors(100);
            if (current == 10) {
                throw new DatashifterException("Max error threshold (1000) reached");
            }
            return null;
        }).when(errorHandler).handleMappingErrors(eq(ctx), eq(pt), eq(ttm), eq(mappingResult), anyLong());

        AtomicLong lastPublishedRowsProcessed = new AtomicLong(-1);
        doAnswer(invocation -> {
            lastPublishedRowsProcessed.set(ctx.getTotalRowsProcessed().get());
            return null;
        }).when(checkpointHelper).publishProgress(eq(ctx), eq(pt), anyLong(), anyLong(), anyLong(), anyLong(), any());

        assertThrows(DatashifterException.class, () -> batchRunner.executeTableLoop(ctx));

        assertEquals(1000L, ctx.getTotalErrors().get());
        assertEquals(1000L, ctx.getTotalRowsProcessed().get());
        assertEquals(ctx.getTotalErrors().get(), ctx.getTotalRowsProcessed().get());
        assertEquals(1000L, lastPublishedRowsProcessed.get());
        verify(checkpointHelper, times(10)).publishProgress(eq(ctx), eq(pt), anyLong(), eq(100L), eq(0L), eq(1000L), any());
    }
}
