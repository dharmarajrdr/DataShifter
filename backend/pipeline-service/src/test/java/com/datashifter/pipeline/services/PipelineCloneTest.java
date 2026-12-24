package com.datashifter.pipeline.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.datashifter.common.dtos.PipelineDtos.PipelineResponse;
import com.datashifter.common.enums.FilterOperator;
import com.datashifter.common.enums.LogicalOperator;
import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.enums.TableMappingType;
import com.datashifter.common.enums.TransformFunction;
import com.datashifter.common.enums.WriteMode;
import com.datashifter.common.models.ColumnMapping;
import com.datashifter.common.models.Filter;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.models.PipelineTable;
import com.datashifter.common.models.TargetTableMapping;
import com.datashifter.common.models.Transformation;
import com.datashifter.pipeline.repositories.PipelineRepository;
import com.datashifter.pipeline.services.implementations.PipelineMapper;
import com.datashifter.pipeline.services.implementations.PipelineServiceImpl;

@ExtendWith(MockitoExtension.class)
class PipelineCloneTest {

    @Mock
    private PipelineRepository pipelineRepository;

    @Mock
    private PipelineMapper pipelineMapper;

    @InjectMocks
    private PipelineServiceImpl pipelineService;

    @Test
    void clonePipeline_deepCopiesSettingsTablesAndMappingsFromDeployedStatus() {
        Pipeline source = Pipeline.builder()
                .name("Orders Sync")
                .description("Sync orders")
                .sourceConnectionId("src-conn-1")
                .targetConnectionId("tgt-conn-1")
                .sourceConfig("{\"fetchSize\":500}")
                .targetConfig("{\"batchSize\":200}")
                .status(PipelineStatus.DEPLOYED)
                .chunkSize(5000)
                .defaultWriteMode(WriteMode.UPSERT)
                .ignoreExceptions(true)
                .maxErrorThreshold(42)
                .logSourceRow(false)
                .parallelWorkers(4)
                .deploymentGroupId("dg-1")
                .lastDeploymentGroupId("dg-1")
                .assignedNodeId("node-1")
                .build();
        source.setId("pipe-1");

        PipelineTable srcTable = PipelineTable.builder()
                .pipeline(source)
                .sourceTable("ORDERS")
                .executionOrder(1)
                .mappingType(TableMappingType.ONE_TO_ONE)
                .build();
        srcTable.setId("tbl-1");

        Filter srcFilter = Filter.builder()
                .pipelineTable(srcTable)
                .columnName("STATUS")
                .operator(FilterOperator.EQUALS)
                .value("OPEN")
                .logicalOperator(LogicalOperator.AND)
                .filterOrder(1)
                .build();
        srcFilter.setId("flt-1");
        srcTable.getFilters().add(srcFilter);

        TargetTableMapping srcTarget = TargetTableMapping.builder()
                .pipelineTable(srcTable)
                .targetTable("ORDERS_TGT")
                .writeMode(WriteMode.UPSERT)
                .build();
        srcTarget.setId("ttm-1");

        ColumnMapping srcCol = ColumnMapping.builder()
                .targetTableMapping(srcTarget)
                .sourceColumn("ORDER_ID")
                .sourceType("NUMBER")
                .targetColumn("ORDER_ID")
                .targetType("BIGINT")
                .mappingOrder(1)
                .build();
        srcCol.setId("col-1");

        Transformation srcTx = Transformation.builder()
                .columnMapping(srcCol)
                .functionName(TransformFunction.TRIM)
                .executionOrder(1)
                .build();
        srcTx.setId("tx-1");
        srcCol.getTransformations().add(srcTx);

        srcTarget.getColumnMappings().add(srcCol);
        srcTable.getTargetTableMappings().add(srcTarget);
        source.getPipelineTables().add(srcTable);

        when(pipelineMapper.findEntity("pipe-1")).thenReturn(source);
        when(pipelineRepository.save(any(Pipeline.class))).thenAnswer(inv -> inv.getArgument(0));
        when(pipelineMapper.toResponse(any(Pipeline.class))).thenAnswer(inv -> {
            Pipeline saved = inv.getArgument(0);
            return PipelineResponse.builder()
                    .name(saved.getName())
                    .status(saved.getStatus())
                    .build();
        });

        PipelineResponse response = pipelineService.clonePipeline("pipe-1");

        ArgumentCaptor<Pipeline> captor = ArgumentCaptor.forClass(Pipeline.class);
        verify(pipelineRepository).save(captor.capture());
        Pipeline cloned = captor.getValue();

        assertEquals("Orders Sync (Copy)", response.getName());
        assertEquals(PipelineStatus.NOT_VALIDATED, response.getStatus());

        assertNull(cloned.getId());
        assertEquals("Orders Sync (Copy)", cloned.getName());
        assertEquals("Sync orders", cloned.getDescription());
        assertEquals(PipelineStatus.NOT_VALIDATED, cloned.getStatus());
        assertNull(cloned.getDeploymentGroupId());
        assertNull(cloned.getLastDeploymentGroupId());
        assertNull(cloned.getAssignedNodeId());
        assertEquals("src-conn-1", cloned.getSourceConnectionId());
        assertEquals("tgt-conn-1", cloned.getTargetConnectionId());
        assertEquals("{\"fetchSize\":500}", cloned.getSourceConfig());
        assertEquals("{\"batchSize\":200}", cloned.getTargetConfig());
        assertEquals(5000, cloned.getChunkSize());
        assertEquals(WriteMode.UPSERT, cloned.getDefaultWriteMode());
        assertTrue(cloned.getIgnoreExceptions());
        assertEquals(42, cloned.getMaxErrorThreshold());
        assertFalse(cloned.getLogSourceRow());
        assertEquals(4, cloned.getParallelWorkers());

        assertEquals(1, cloned.getPipelineTables().size());
        PipelineTable clonedTable = cloned.getPipelineTables().iterator().next();
        assertNull(clonedTable.getId());
        assertSame(cloned, clonedTable.getPipeline());
        assertEquals("ORDERS", clonedTable.getSourceTable());

        assertEquals(1, clonedTable.getFilters().size());
        Filter clonedFilter = clonedTable.getFilters().iterator().next();
        assertNull(clonedFilter.getId());
        assertSame(clonedTable, clonedFilter.getPipelineTable());
        assertEquals("STATUS", clonedFilter.getColumnName());

        assertEquals(1, clonedTable.getTargetTableMappings().size());
        TargetTableMapping clonedTarget = clonedTable.getTargetTableMappings().iterator().next();
        assertNull(clonedTarget.getId());
        assertSame(clonedTable, clonedTarget.getPipelineTable());
        assertEquals("ORDERS_TGT", clonedTarget.getTargetTable());

        assertEquals(1, clonedTarget.getColumnMappings().size());
        ColumnMapping clonedCol = clonedTarget.getColumnMappings().iterator().next();
        assertNull(clonedCol.getId());
        assertSame(clonedTarget, clonedCol.getTargetTableMapping());
        assertEquals("ORDER_ID", clonedCol.getSourceColumn());

        assertEquals(1, clonedCol.getTransformations().size());
        Transformation clonedTx = clonedCol.getTransformations().iterator().next();
        assertNull(clonedTx.getId());
        assertSame(clonedCol, clonedTx.getColumnMapping());
        assertEquals(TransformFunction.TRIM, clonedTx.getFunctionName());
    }
}
