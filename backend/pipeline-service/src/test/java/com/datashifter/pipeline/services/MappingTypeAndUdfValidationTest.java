package com.datashifter.pipeline.services;

import com.datashifter.common.dtos.ConnectionDtos.ColumnMetadata;
import com.datashifter.common.enums.DatabaseType;
import com.datashifter.common.enums.TransformFunction;
import com.datashifter.common.enums.WriteMode;
import com.datashifter.common.models.*;
import com.datashifter.common.repositories.UdfDefinitionRepository;
import com.datashifter.connector.spi.interfaces.ConnectionConfig;
import com.datashifter.connector.spi.interfaces.DatabaseConnector;
import com.datashifter.pipeline.services.implementations.MappingService;
import com.datashifter.pipeline.validation.PipelineValidationChain;
import com.datashifter.pipeline.validation.datatype.DatabaseTypeDialectFactory;
import com.datashifter.pipeline.validation.datatype.TransformTypeResolver;
import com.datashifter.pipeline.validation.steps.ColumnDataTypeValidationStep;
import com.datashifter.pipeline.validation.steps.ColumnMappingValidationStep;
import com.datashifter.pipeline.validation.steps.UdfReferenceValidationStep;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MappingTypeAndUdfValidationTest extends MappingServiceValidationTestBase {

    @Test
    void testStep2PassesWithBuiltInTransformsAndSkipsUdfMappings() {
        String sourceConnId = "conn-source-pg";
        String targetConnId = "conn-target-ora";

        Connection sourceConn = Connection.builder()
                .dbType(DatabaseType.POSTGRESQL)
                .host("localhost").port(5432).databaseName("srcdb")
                .encryptedPassword(com.datashifter.common.utils.EncryptionUtil.encrypt("test"))
                .build();
        sourceConn.setId(sourceConnId);

        Connection targetConn = Connection.builder()
                .dbType(DatabaseType.ORACLE)
                .host("localhost").port(1521).databaseName("ORCL")
                .encryptedPassword(com.datashifter.common.utils.EncryptionUtil.encrypt("test"))
                .build();
        targetConn.setId(targetConnId);

        DatabaseConnector sourceConnector = mock(DatabaseConnector.class);
        DatabaseConnector targetConnector = mock(DatabaseConnector.class);

        when(connectionRepository.findById(sourceConnId)).thenReturn(Optional.of(sourceConn));
        when(connectionRepository.findById(targetConnId)).thenReturn(Optional.of(targetConn));
        when(connectorFactory.getConnector(DatabaseType.POSTGRESQL)).thenReturn(sourceConnector);
        when(connectorFactory.getConnector(DatabaseType.ORACLE)).thenReturn(targetConnector);

        List<ColumnMetadata> sourceCols = List.of(
                ColumnMetadata.builder().columnName("id").dataType("BIGINT").nullable(false).primaryKey(true).build(),
                ColumnMetadata.builder().columnName("date_str").dataType("VARCHAR").nullable(false).primaryKey(false).build(),
                ColumnMetadata.builder().columnName("is_active").dataType("BOOLEAN").nullable(false).primaryKey(false).build(),
                ColumnMetadata.builder().columnName("epoch_ms").dataType("BIGINT").nullable(false).primaryKey(false).build()
        );
        List<ColumnMetadata> targetCols = List.of(
                ColumnMetadata.builder().columnName("ID").dataType("NUMBER").nullable(false).primaryKey(true).build(),
                ColumnMetadata.builder().columnName("EVENT_DATE").dataType("TIMESTAMP(6)").nullable(false).primaryKey(false).build(),
                ColumnMetadata.builder().columnName("ACTIVE_FLAG").dataType("NUMBER").nullable(false).primaryKey(false).build(),
                ColumnMetadata.builder().columnName("UDF_TIMESTAMP").dataType("TIMESTAMP(6)").nullable(false).primaryKey(false).build()
        );

        when(sourceConnector.getColumns(any(ConnectionConfig.class), eq("events"))).thenReturn(sourceCols);
        when(targetConnector.getColumns(any(ConnectionConfig.class), eq("EVENTS_TARGET"))).thenReturn(targetCols);

        Pipeline pipeline = Pipeline.builder()
                .sourceConnectionId(sourceConnId)
                .targetConnectionId(targetConnId)
                .build();

        PipelineTable pt = PipelineTable.builder().pipeline(pipeline).sourceTable("events").build();
        TargetTableMapping ttm = TargetTableMapping.builder()
                .pipelineTable(pt).targetTable("EVENTS_TARGET").writeMode(WriteMode.UPSERT).build();

        // 1. BIGINT -> NUMBER (compatible Numeric <-> Numeric)
        ttm.getColumnMappings().add(ColumnMapping.builder()
                .targetTableMapping(ttm).sourceColumn("id").targetColumn("ID").mappingOrder(0).build());

        // 2. VARCHAR -> TO_DATE -> TIMESTAMP(6) (built-in transform produces DATE_TIME)
        ColumnMapping dateMapping = ColumnMapping.builder()
                .targetTableMapping(ttm).sourceColumn("date_str").targetColumn("EVENT_DATE").mappingOrder(1).build();
        dateMapping.getTransformations().add(Transformation.builder()
                .columnMapping(dateMapping)
                .functionName(TransformFunction.TO_DATE)
                .arguments("'yyyy-MM-dd'")
                .executionOrder(0)
                .build());
        ttm.getColumnMappings().add(dateMapping);

        // 3. Postgres BOOLEAN -> Oracle NUMBER (compatible Boolean <-> Oracle Numeric)
        ttm.getColumnMappings().add(ColumnMapping.builder()
                .targetTableMapping(ttm).sourceColumn("is_active").targetColumn("ACTIVE_FLAG").mappingOrder(2).build());

        // 4. BIGINT -> UDF -> TIMESTAMP(6) (skipped at compile time because it uses a UDF)
        ColumnMapping udfMapping = ColumnMapping.builder()
                .targetTableMapping(ttm).sourceColumn("epoch_ms").targetColumn("UDF_TIMESTAMP").mappingOrder(3).build();
        udfMapping.getTransformations().add(Transformation.builder()
                .columnMapping(udfMapping)
                .functionName(TransformFunction.UDF)
                .arguments("{\"udfId\":\"123\"}")
                .executionOrder(0)
                .build());
        ttm.getColumnMappings().add(udfMapping);

        pt.getTargetTableMappings().add(ttm);
        pipeline.getPipelineTables().add(pt);

        List<String> errors = mappingService.validatePipeline(pipeline);

        assertTrue(errors.isEmpty(), "Expected no validation errors, got: " + errors);
    }

    @Test
    void testUdfReferenceValidationStepDetectsMissingUdfClassAndMethodBeforeDataTypeStep() {
        String sourceConnId = "conn-source-pg";
        String targetConnId = "conn-target-ora";

        Connection sourceConn = Connection.builder()
                .dbType(DatabaseType.POSTGRESQL)
                .host("localhost").port(5432).databaseName("srcdb")
                .encryptedPassword(com.datashifter.common.utils.EncryptionUtil.encrypt("test"))
                .build();
        sourceConn.setId(sourceConnId);

        Connection targetConn = Connection.builder()
                .dbType(DatabaseType.ORACLE)
                .host("localhost").port(1521).databaseName("ORCL")
                .encryptedPassword(com.datashifter.common.utils.EncryptionUtil.encrypt("test"))
                .build();
        targetConn.setId(targetConnId);

        when(connectionRepository.findById(sourceConnId)).thenReturn(Optional.of(sourceConn));
        when(connectionRepository.findById(targetConnId)).thenReturn(Optional.of(targetConn));
        when(connectorFactory.getConnector(DatabaseType.ORACLE)).thenReturn(databaseConnector);

        List<ColumnMetadata> targetCols = List.of(
                ColumnMetadata.builder().columnName("ID").dataType("NUMBER").nullable(false).primaryKey(true).build(),
                ColumnMetadata.builder().columnName("EMAIL_ADDRESS").dataType("VARCHAR2").nullable(false).primaryKey(false).build()
        );
        when(databaseConnector.getColumns(any(ConnectionConfig.class), eq("CUSTOMER_MASTER"))).thenReturn(targetCols);

        UdfDefinitionRepository udfRepo = mock(UdfDefinitionRepository.class);
        when(udfRepo.findFirstByNameOrderByUpdatedAtDesc("datashifter-valid-udf-0.1.4"))
                .thenReturn(Optional.empty());

        PipelineValidationChain chain = new PipelineValidationChain(List.of(
                new ColumnMappingValidationStep(),
                new UdfReferenceValidationStep(udfRepo),
                new ColumnDataTypeValidationStep(
                        new DatabaseTypeDialectFactory(),
                        new TransformTypeResolver())));

        MappingService svcWithUdfValidation = new MappingService(
                pipelineRepository, connectorFactory, connectionRepository, new ObjectMapper(), chain);

        Pipeline pipeline = Pipeline.builder()
                .sourceConnectionId(sourceConnId)
                .targetConnectionId(targetConnId)
                .build();

        PipelineTable pt = PipelineTable.builder().pipeline(pipeline).sourceTable("customers").build();
        TargetTableMapping ttm = TargetTableMapping.builder()
                .pipelineTable(pt).targetTable("CUSTOMER_MASTER").writeMode(WriteMode.UPSERT).build();

        ttm.getColumnMappings().add(ColumnMapping.builder()
                .targetTableMapping(ttm).sourceColumn("id").targetColumn("ID").mappingOrder(0).build());

        ColumnMapping emailMapping = ColumnMapping.builder()
                .targetTableMapping(ttm).sourceColumn("email").targetColumn("EMAIL_ADDRESS").mappingOrder(1).build();
        emailMapping.getTransformations().add(Transformation.builder()
                .columnMapping(emailMapping)
                .functionName(TransformFunction.UDF)
                .arguments("{\"udfName\":\"datashifter-valid-udf-0.1.4\",\"className\":\"com.datashifter.fixtures.CustomerFunctions\",\"methodName\":\"normalizeEmail\"}")
                .executionOrder(0)
                .build());
        ttm.getColumnMappings().add(emailMapping);

        pt.getTargetTableMappings().add(ttm);
        pipeline.getPipelineTables().add(pt);

        List<String> errors = svcWithUdfValidation.validatePipeline(pipeline);

        assertEquals(1, errors.size());
        assertTrue(errors.get(0).contains("UDF 'datashifter-valid-udf-0.1.4' does not exist"), "Got: " + errors.get(0));
    }
}
