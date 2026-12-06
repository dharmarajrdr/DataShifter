package com.datashifter.pipeline.services;

import com.datashifter.common.dtos.ConnectionDtos.ColumnMetadata;
import com.datashifter.common.enums.DatabaseType;
import com.datashifter.common.enums.TransformFunction;
import com.datashifter.common.enums.WriteMode;
import com.datashifter.common.models.*;
import com.datashifter.connector.spi.interfaces.ConnectionConfig;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class MappingColumnValidationTest extends MappingServiceValidationTestBase {

    @Test
    void testValidationFailsWhenNotNullColumnIsUnmapped() throws Exception {
        String targetConnId = "conn-target-1";
        Connection targetConn = Connection.builder()
                .dbType(DatabaseType.POSTGRESQL)
                .host("localhost")
                .port(5432)
                .databaseName("testdb")
                .encryptedPassword(com.datashifter.common.utils.EncryptionUtil.encrypt("test"))
                .build();
        targetConn.setId(targetConnId);

        when(connectionRepository.findById(targetConnId)).thenReturn(Optional.of(targetConn));
        when(connectorFactory.getConnector(DatabaseType.POSTGRESQL)).thenReturn(databaseConnector);

        List<ColumnMetadata> targetCols = List.of(
                ColumnMetadata.builder().columnName("id").dataType("bigint").nullable(false).primaryKey(true).build(),
                ColumnMetadata.builder().columnName("name").dataType("varchar").nullable(false).primaryKey(false).build(),
                ColumnMetadata.builder().columnName("bio").dataType("text").nullable(true).primaryKey(false).build()
        );
        when(databaseConnector.getColumns(any(ConnectionConfig.class), eq("users"))).thenReturn(targetCols);

        Pipeline pipeline = Pipeline.builder()
                .targetConnectionId(targetConnId)
                .build();

        PipelineTable pt = PipelineTable.builder()
                .pipeline(pipeline)
                .sourceTable("src_users")
                .build();

        TargetTableMapping ttm = TargetTableMapping.builder()
                .pipelineTable(pt)
                .targetTable("users")
                .writeMode(WriteMode.INSERT_IGNORE)
                .build();

        // Only id is mapped, 'name' (NOT NULL) is unmapped
        ColumnMapping cm = ColumnMapping.builder()
                .targetTableMapping(ttm)
                .sourceColumn("id")
                .targetColumn("id")
                .build();
        ttm.getColumnMappings().add(cm);
        pt.getTargetTableMappings().add(ttm);
        pipeline.getPipelineTables().add(pt);

        List<String> errors = mappingService.validatePipeline(pipeline);

        assertFalse(errors.isEmpty());
        assertTrue(errors.stream().anyMatch(e -> e.contains("name") && e.contains("NOT NULL")));
    }

    @Test
    void testValidationPassesWhenAllNotNullColumnsMapped() throws Exception {
        String targetConnId = "conn-target-1";
        Connection targetConn = Connection.builder()
                .dbType(DatabaseType.POSTGRESQL)
                .host("localhost")
                .port(5432)
                .databaseName("testdb")
                .encryptedPassword(com.datashifter.common.utils.EncryptionUtil.encrypt("test"))
                .build();
        targetConn.setId(targetConnId);

        when(connectionRepository.findById(targetConnId)).thenReturn(Optional.of(targetConn));
        when(connectorFactory.getConnector(DatabaseType.POSTGRESQL)).thenReturn(databaseConnector);

        List<ColumnMetadata> targetCols = List.of(
                ColumnMetadata.builder().columnName("id").dataType("bigint").nullable(false).primaryKey(true).build(),
                ColumnMetadata.builder().columnName("name").dataType("varchar").nullable(false).primaryKey(false).build(),
                ColumnMetadata.builder().columnName("bio").dataType("text").nullable(true).primaryKey(false).build()
        );
        when(databaseConnector.getColumns(any(ConnectionConfig.class), eq("users"))).thenReturn(targetCols);

        Pipeline pipeline = Pipeline.builder()
                .targetConnectionId(targetConnId)
                .build();

        PipelineTable pt = PipelineTable.builder()
                .pipeline(pipeline)
                .sourceTable("src_users")
                .build();

        TargetTableMapping ttm = TargetTableMapping.builder()
                .pipelineTable(pt)
                .targetTable("users")
                .writeMode(WriteMode.INSERT_IGNORE)
                .build();

        ttm.getColumnMappings().add(ColumnMapping.builder().targetTableMapping(ttm).sourceColumn("id").targetColumn("id").build());
        ttm.getColumnMappings().add(ColumnMapping.builder().targetTableMapping(ttm).sourceColumn("name").targetColumn("name").build());
        pt.getTargetTableMappings().add(ttm);
        pipeline.getPipelineTables().add(pt);

        List<String> errors = mappingService.validatePipeline(pipeline);

        assertTrue(errors.isEmpty(), "Expected no validation errors, got: " + errors);
    }

    @Test
    void testValidationFailsWhenNotNullColumnMappingHasNoSourceAndNoSystemValue() throws Exception {
        String targetConnId = "conn-target-1";
        Connection targetConn = Connection.builder()
                .dbType(DatabaseType.POSTGRESQL)
                .host("localhost")
                .port(5432)
                .databaseName("testdb")
                .encryptedPassword(com.datashifter.common.utils.EncryptionUtil.encrypt("test"))
                .build();
        targetConn.setId(targetConnId);

        when(connectionRepository.findById(targetConnId)).thenReturn(Optional.of(targetConn));
        when(connectorFactory.getConnector(DatabaseType.POSTGRESQL)).thenReturn(databaseConnector);

        List<ColumnMetadata> targetCols = List.of(
                ColumnMetadata.builder().columnName("id").dataType("bigint").nullable(false).primaryKey(true).build(),
                ColumnMetadata.builder().columnName("name").dataType("varchar").nullable(false).primaryKey(false).build()
        );
        when(databaseConnector.getColumns(any(ConnectionConfig.class), eq("users"))).thenReturn(targetCols);

        Pipeline pipeline = Pipeline.builder().targetConnectionId(targetConnId).build();
        PipelineTable pt = PipelineTable.builder().pipeline(pipeline).sourceTable("src_users").build();
        TargetTableMapping ttm = TargetTableMapping.builder().pipelineTable(pt).targetTable("users").writeMode(WriteMode.INSERT_IGNORE).build();

        // 'id' is mapped from source, but 'name' entry has NO source, NO default value, and NO system value
        ttm.getColumnMappings().add(ColumnMapping.builder().targetTableMapping(ttm).sourceColumn("id").targetColumn("id").build());
        ttm.getColumnMappings().add(ColumnMapping.builder().targetTableMapping(ttm).sourceColumn(null).targetColumn("name").build());
        pt.getTargetTableMappings().add(ttm);
        pipeline.getPipelineTables().add(pt);

        List<String> errors = mappingService.validatePipeline(pipeline);

        assertFalse(errors.isEmpty());
        assertTrue(errors.stream().anyMatch(e -> e.contains("name") && e.contains("NOT NULL")));
    }

    @Test
    void testValidationPassesWhenNotNullColumnHasSystemValue() throws Exception {
        String targetConnId = "conn-target-1";
        Connection targetConn = Connection.builder()
                .dbType(DatabaseType.POSTGRESQL)
                .host("localhost")
                .port(5432)
                .databaseName("testdb")
                .encryptedPassword(com.datashifter.common.utils.EncryptionUtil.encrypt("test"))
                .build();
        targetConn.setId(targetConnId);

        when(connectionRepository.findById(targetConnId)).thenReturn(Optional.of(targetConn));
        when(connectorFactory.getConnector(DatabaseType.POSTGRESQL)).thenReturn(databaseConnector);

        List<ColumnMetadata> targetCols = List.of(
                ColumnMetadata.builder().columnName("id").dataType("bigint").nullable(false).primaryKey(true).build(),
                ColumnMetadata.builder().columnName("created_at").dataType("timestamp").nullable(false).primaryKey(false).build()
        );
        when(databaseConnector.getColumns(any(ConnectionConfig.class), eq("users"))).thenReturn(targetCols);

        Pipeline pipeline = Pipeline.builder().targetConnectionId(targetConnId).build();
        PipelineTable pt = PipelineTable.builder().pipeline(pipeline).sourceTable("src_users").build();
        TargetTableMapping ttm = TargetTableMapping.builder().pipelineTable(pt).targetTable("users").writeMode(WriteMode.INSERT_IGNORE).build();

        ttm.getColumnMappings().add(ColumnMapping.builder().targetTableMapping(ttm).sourceColumn("id").targetColumn("id").build());
        ttm.getColumnMappings().add(ColumnMapping.builder()
                .targetTableMapping(ttm)
                .sourceColumn(null)
                .targetColumn("created_at")
                .transformations(Set.of(Transformation.builder().functionName(TransformFunction.CURRENT_TIMESTAMP).build()))
                .build());
        pt.getTargetTableMappings().add(ttm);
        pipeline.getPipelineTables().add(pt);

        List<String> errors = mappingService.validatePipeline(pipeline);

        assertTrue(errors.isEmpty(), "Expected no validation errors with CURRENT_TIMESTAMP system value, got: " + errors);
    }

    @Test
    void testValidationFailsWhenStaticValueArgumentIsBlank() throws Exception {
        String targetConnId = "conn-target-1";
        Connection targetConn = Connection.builder()
                .dbType(DatabaseType.POSTGRESQL)
                .host("localhost")
                .port(5432)
                .databaseName("testdb")
                .encryptedPassword(com.datashifter.common.utils.EncryptionUtil.encrypt("test"))
                .build();
        targetConn.setId(targetConnId);

        when(connectionRepository.findById(targetConnId)).thenReturn(Optional.of(targetConn));
        when(connectorFactory.getConnector(DatabaseType.POSTGRESQL)).thenReturn(databaseConnector);

        List<ColumnMetadata> targetCols = List.of(
                ColumnMetadata.builder().columnName("id").dataType("bigint").nullable(false).primaryKey(true).build(),
                ColumnMetadata.builder().columnName("status").dataType("varchar").nullable(false).primaryKey(false).build()
        );
        when(databaseConnector.getColumns(any(ConnectionConfig.class), eq("users"))).thenReturn(targetCols);

        Pipeline pipeline = Pipeline.builder().targetConnectionId(targetConnId).build();
        PipelineTable pt = PipelineTable.builder().pipeline(pipeline).sourceTable("src_users").build();
        TargetTableMapping ttm = TargetTableMapping.builder().pipelineTable(pt).targetTable("users").writeMode(WriteMode.INSERT_IGNORE).build();

        ttm.getColumnMappings().add(ColumnMapping.builder().targetTableMapping(ttm).sourceColumn("id").targetColumn("id").build());
        ttm.getColumnMappings().add(ColumnMapping.builder()
                .targetTableMapping(ttm)
                .sourceColumn(null)
                .targetColumn("status")
                .transformations(Set.of(Transformation.builder().functionName(TransformFunction.STATIC_VALUE).arguments("   ").build()))
                .build());
        pt.getTargetTableMappings().add(ttm);
        pipeline.getPipelineTables().add(pt);

        List<String> errors = mappingService.validatePipeline(pipeline);

        assertFalse(errors.isEmpty());
        assertTrue(errors.stream().anyMatch(e -> e.contains("status") && e.contains("NOT NULL")));
    }

    @Test
    void testValidationFailsWhenTargetAdapterHasRelationalConnectionAndNotNullColumnUnmapped() throws Exception {
        String targetConnId = "conn-target-1";
        Connection targetConn = Connection.builder()
                .dbType(DatabaseType.ORACLE)
                .host("localhost")
                .port(1521)
                .databaseName("FREEPDB1")
                .encryptedPassword(com.datashifter.common.utils.EncryptionUtil.encrypt("test"))
                .build();
        targetConn.setId(targetConnId);

        when(connectionRepository.findById(targetConnId)).thenReturn(Optional.of(targetConn));
        when(connectorFactory.getConnector(DatabaseType.ORACLE)).thenReturn(databaseConnector);

        List<ColumnMetadata> targetCols = List.of(
                ColumnMetadata.builder().columnName("ID").dataType("NUMBER").nullable(false).primaryKey(true).build(),
                ColumnMetadata.builder().columnName("QTY").dataType("NUMBER").nullable(false).primaryKey(false).build(),
                ColumnMetadata.builder().columnName("PRICE_EACH").dataType("NUMBER").nullable(false).primaryKey(false).build()
        );
        when(databaseConnector.getColumns(any(ConnectionConfig.class), eq("SALES_ORDER_LINE"))).thenReturn(targetCols);

        // Pipeline with targetAdapterId ("oracle-writer") AND relational targetConnectionId
        Pipeline pipeline = Pipeline.builder()
                .targetConnectionId(targetConnId)
                .targetAdapterId("oracle-writer")
                .build();
        PipelineTable pt = PipelineTable.builder().pipeline(pipeline).sourceTable("order_items").build();
        TargetTableMapping ttm = TargetTableMapping.builder().pipelineTable(pt).targetTable("SALES_ORDER_LINE").writeMode(WriteMode.INSERT_IGNORE).build();

        // Only ID is mapped, QTY and PRICE_EACH are unmapped
        ttm.getColumnMappings().add(ColumnMapping.builder().targetTableMapping(ttm).sourceColumn("order_item_id").targetColumn("ID").build());
        pt.getTargetTableMappings().add(ttm);
        pipeline.getPipelineTables().add(pt);

        List<String> errors = mappingService.validatePipeline(pipeline);

        assertFalse(errors.isEmpty(), "Should fail validation when NOT NULL columns are unmapped even with targetAdapterId");
        assertTrue(errors.stream().anyMatch(e -> e.contains("QTY") && e.contains("NOT NULL")));
        assertTrue(errors.stream().anyMatch(e -> e.contains("PRICE_EACH") && e.contains("NOT NULL")));
    }
}
