package com.datashifter.execution.services.implementations;

import com.datashifter.adapter.sdk.AdapterConfig;
import com.datashifter.adapter.sdk.DataReader;
import com.datashifter.common.enums.DatabaseType;
import com.datashifter.common.enums.PipelineMode;
import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.models.PipelineTable;
import com.datashifter.connector.factories.ConnectorFactory;
import com.datashifter.connector.spi.interfaces.ConnectionConfig;
import com.datashifter.connector.spi.interfaces.DatabaseConnector;
import com.datashifter.execution.adapters.AdapterEnforcementService;
import com.datashifter.execution.adapters.AdapterExecutionBridge;
import com.datashifter.execution.adapters.AdapterExecutionManager;
import com.datashifter.execution.cdc.CdcStreamExecutor;
import com.datashifter.execution.checkpoint.CheckpointManager;
import com.datashifter.execution.checkpoint.FencedCheckpointService;
import com.datashifter.execution.consumers.CommandRegistry;
import com.datashifter.execution.contexts.ExecutionContext;
import com.datashifter.execution.parallel.ChunkSizeTuner;
import com.datashifter.execution.parallel.ParallelChunkProcessor;
import com.datashifter.execution.parallel.ParallelConfig;
import com.datashifter.execution.repositories.ExecutionConnectionRepository;
import com.datashifter.execution.repositories.ExecutionPipelineRepository;
import com.datashifter.execution.services.DistributedLeaseService;
import com.datashifter.execution.services.WorkerHeartbeatService;
import com.datashifter.execution.strategies.transformers.UdfExecutionManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExecutionServiceLeaseAndCheckpointTest {

    @Mock private ExecutionPipelineRepository pipelineRepo;
    @Mock private ExecutionConnectionRepository connectionRepo;
    @Mock private ConnectorFactory connectorFactory;
    @Mock private KafkaTemplate<String, Object> kafkaTemplate;
    @Mock private UdfExecutionManager udfExecutionManager;
    @Mock private CdcStreamExecutor cdcStreamExecutor;
    @Mock private AdapterEnforcementService adapterEnforcementService;
    @Mock private ExecutionFailurePublisher executionFailurePublisher;
    @Mock private ExecutionCheckpointHelper checkpointHelper;
    @Mock private ExecutionBatchRunner batchRunner;
    @Mock private DistributedLeaseService distributedLeaseService;
    @Mock private WorkerHeartbeatService workerHeartbeatService;

    @Mock private CheckpointManager checkpointManager;
    @Mock private ColumnMapperService columnMapperService;
    @Mock private CommandRegistry commandRegistry;
    @Mock private ChunkSizeTuner chunkSizeTuner;
    @Mock private ParallelChunkProcessor parallelChunkProcessor;
    @Mock private ParallelConfig parallelConfig;
    @Mock private AdapterExecutionManager adapterExecutionManager;
    @Mock private AdapterExecutionBridge adapterExecutionBridge;
    @Mock private ExecutionErrorHandler errorHandler;
    @Mock private FencedCheckpointService fencedCheckpointService;

    private ExecutionServiceImpl executionService;
    private ExecutionBatchRunner realBatchRunner;

    @BeforeEach
    void setUp() {
        executionService = new ExecutionServiceImpl(
                pipelineRepo, connectionRepo, connectorFactory, kafkaTemplate,
                udfExecutionManager, cdcStreamExecutor, adapterEnforcementService,
                executionFailurePublisher, checkpointHelper, batchRunner,
                distributedLeaseService, workerHeartbeatService
        );
        realBatchRunner = new ExecutionBatchRunner(
                connectorFactory, checkpointManager, columnMapperService, commandRegistry,
                chunkSizeTuner, parallelChunkProcessor, parallelConfig,
                adapterExecutionManager, adapterExecutionBridge, checkpointHelper,
                errorHandler, fencedCheckpointService
        );
    }

    @Test
    void execute_acquiresLease_runsPipeline_andReleasesLeaseInFinally() {
        UUID pipelineUuid = UUID.randomUUID();
        String pipelineId = pipelineUuid.toString();
        String executionLogId = "exec-1";
        String nodeId = "worker-node-1";
        long epoch = 42L;

        when(workerHeartbeatService.getNodeId()).thenReturn(nodeId);
        when(distributedLeaseService.acquireLease(pipelineUuid, nodeId))
                .thenReturn(new DistributedLeaseService.LeaseResult(true, epoch, nodeId));

        Pipeline pipeline = new Pipeline();
        pipeline.setId(pipelineId);
        pipeline.setPipelineMode(PipelineMode.BATCH);
        when(pipelineRepo.findByIdWithFullGraph(pipelineId)).thenReturn(Optional.of(pipeline));

        ExecutionContext ctx = ExecutionContext.builder()
                .pipelineId(pipelineId)
                .executionLogId(executionLogId)
                .pipeline(pipeline)
                .startedAt(Instant.now())
                .build();
        when(checkpointHelper.buildContext(pipeline, executionLogId)).thenReturn(ctx);
        when(checkpointHelper.formatEta(anyLong())).thenReturn("1s");

        executionService.execute(pipelineId, executionLogId);

        assertEquals(epoch, ctx.getLeaseEpoch());
        InOrder inOrder = inOrder(distributedLeaseService, batchRunner);
        inOrder.verify(distributedLeaseService).acquireLease(pipelineUuid, nodeId);
        inOrder.verify(batchRunner).executeTableLoop(ctx);
        inOrder.verify(distributedLeaseService).releaseLease(pipelineUuid, nodeId, epoch);
        assertEquals(PipelineStatus.COMPLETED, pipeline.getStatus());
    }

    @Test
    void execute_skipsExecution_whenLeaseNotAcquired() {
        UUID pipelineUuid = UUID.randomUUID();
        String pipelineId = pipelineUuid.toString();
        String nodeId = "worker-node-1";

        when(workerHeartbeatService.getNodeId()).thenReturn(nodeId);
        when(distributedLeaseService.acquireLease(pipelineUuid, nodeId))
                .thenReturn(new DistributedLeaseService.LeaseResult(false, 7L, "other-node"));

        executionService.execute(pipelineId, "exec-2");

        verifyNoInteractions(pipelineRepo, batchRunner);
        verify(distributedLeaseService, never()).releaseLease(any(), any(), anyLong());
    }

    @Test
    void executeTableLoop_loadsAndSavesFencedCheckpointWithLeaseEpoch() throws Exception {
        UUID pipelineUuid = UUID.randomUUID();
        String pipelineId = pipelineUuid.toString();
        long epoch = 99L;

        PipelineTable table = new PipelineTable();
        table.setSourceTable("orders");
        Pipeline pipeline = new Pipeline();
        pipeline.setId(pipelineId);
        pipeline.setPipelineTables(Set.of(table));

        ExecutionContext ctx = ExecutionContext.builder()
                .pipelineId(pipelineId)
                .pipeline(pipeline)
                .sourceConfig(ConnectionConfig.builder().dbType(DatabaseType.POSTGRESQL).build())
                .leaseEpoch(epoch)
                .build();

        DatabaseConnector mockConnector = mock(DatabaseConnector.class);
        when(connectorFactory.getConnector(DatabaseType.POSTGRESQL)).thenReturn(mockConnector);
        DataReader mockReader = mock(DataReader.class);
        when(adapterExecutionManager.parseConfig(any())).thenReturn(AdapterConfig.builder().build());
        when(adapterExecutionManager.getReader(any(), any())).thenReturn(mockReader);
        when(mockReader.readChunk(any(), any(), any(), any(), anyInt())).thenReturn(List.of());

        when(checkpointManager.getTotalRowsFromCheckpoints(pipelineId)).thenReturn(0L);
        when(checkpointHelper.estimateTotalRows(eq(ctx), anyList())).thenReturn(0L);
        when(fencedCheckpointService.loadCheckpoint(pipelineUuid, "orders")).thenReturn(Optional.of(5L));
        when(checkpointManager.loadCheckpoint(pipelineId, "orders")).thenReturn(null);
        when(parallelConfig.resolveWorkerCount(any())).thenReturn(1);
        when(chunkSizeTuner.tune(any(), any(), any(), anyInt())).thenReturn(
                ChunkSizeTuner.TuningResult.builder().recommendedChunkSize(1000).build());

        realBatchRunner.executeTableLoop(ctx);

        verify(fencedCheckpointService).loadCheckpoint(pipelineUuid, "orders");
        verify(fencedCheckpointService).saveCheckpoint(pipelineUuid, "orders", -1L, epoch);
    }
}
