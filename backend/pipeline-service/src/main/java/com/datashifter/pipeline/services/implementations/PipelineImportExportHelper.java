package com.datashifter.pipeline.services.implementations;

import com.datashifter.common.dtos.PipelineDtos.*;
import com.datashifter.common.enums.*;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.models.*;
import com.datashifter.common.security.UserContext;
import com.datashifter.common.services.SubscriptionLimitChecker;
import com.datashifter.common.utils.EncryptionUtil;
import com.datashifter.connector.repositories.ConnectionRepository;
import com.datashifter.pipeline.repositories.PipelineRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
@RequiredArgsConstructor
@Slf4j
public class PipelineImportExportHelper {

    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();

    private final PipelineMapper pipelineMapper;
    private final PipelineRepository repository;
    private final ConnectionRepository connectionRepository;
    private final EntityManager entityManager;
    private final SubscriptionLimitChecker limitChecker;

    public PipelineExportDto exportPipeline(String id) {
        Pipeline pipeline = pipelineMapper.findEntity(id);

        if (pipeline.getStatus() == PipelineStatus.DRAFT
                || pipeline.getStatus() == PipelineStatus.NOT_VALIDATED
                || pipeline.getStatus() == PipelineStatus.INVALID) {
            throw new DatashifterException("Export is not permitted when the pipeline is in " + pipeline.getStatus() + " state.");
        }

        Connection sourceConn = connectionRepository.findById(pipeline.getSourceConnectionId()).orElse(null);
        Connection targetConn = connectionRepository.findById(pipeline.getTargetConnectionId()).orElse(null);
        String sourceConnName = sourceConn != null ? sourceConn.getName() : "Unknown";
        String targetConnName = targetConn != null ? targetConn.getName() : "Unknown";

        List<ConnectionConfigDto> connectionDtos = new ArrayList<>();
        if (sourceConn != null) {
            connectionDtos.add(toConnectionConfigDto(sourceConn));
        }
        if (targetConn != null && !targetConn.getName().equals(sourceConnName)) {
            connectionDtos.add(toConnectionConfigDto(targetConn));
        }

        List<PipelineTableConfigDto> tableDtos = pipeline.getPipelineTables().stream()
                .sorted(Comparator.comparing(PipelineTable::getExecutionOrder))
                .map(pt -> PipelineTableConfigDto.builder()
                        .sourceTable(pt.getSourceTable())
                        .sourceSchemaSql(pt.getSourceSchemaSql())
                        .executionOrder(pt.getExecutionOrder())
                        .mappingType(pt.getMappingType())
                        .targetMappings(pt.getTargetTableMappings().stream()
                                .map(ttm -> TargetTableMappingConfigDto.builder()
                                        .targetTable(ttm.getTargetTable())
                                        .writeMode(ttm.getWriteMode())
                                        .columnMappings(ttm.getColumnMappings().stream()
                                                .sorted(Comparator.comparing(ColumnMapping::getMappingOrder))
                                                .map(cm -> ColumnMappingConfigDto.builder()
                                                        .sourceColumn(cm.getSourceColumn())
                                                        .sourceType(cm.getSourceType())
                                                        .targetColumn(cm.getTargetColumn())
                                                        .targetType(cm.getTargetType())
                                                        .mappingOrder(cm.getMappingOrder())
                                                        .defaultValue(cm.getDefaultValue())
                                                        .transformations(cm.getTransformations().stream()
                                                                .sorted(Comparator.comparing(Transformation::getExecutionOrder))
                                                                .map(tr -> TransformationConfigDto.builder()
                                                                        .functionName(tr.getFunctionName())
                                                                        .arguments(formatExportArguments(tr))
                                                                        .executionOrder(tr.getExecutionOrder())
                                                                        .build())
                                                                .toList())
                                                        .build())
                                                .toList())
                                        .build())
                                .toList())
                        .filters(pt.getFilters().stream()
                                .sorted(Comparator.comparing(Filter::getFilterOrder))
                                .map(f -> FilterConfigDto.builder()
                                        .columnName(f.getColumnName())
                                        .operator(f.getOperator())
                                        .value(f.getValue())
                                        .logicalOperator(f.getLogicalOperator())
                                        .filterOrder(f.getFilterOrder())
                                        .build())
                                .toList())
                        .build())
                .toList();

        PipelineConfigDto pipelineDto = PipelineConfigDto.builder()
                .name(pipeline.getName())
                .description(pipeline.getDescription())
                .sourceConnectionName(sourceConnName)
                .targetConnectionName(targetConnName)
                .sourceAdapterId(pipeline.getSourceAdapterId())
                .targetAdapterId(pipeline.getTargetAdapterId())
                .sourceConfig(pipeline.getSourceConfig())
                .targetConfig(pipeline.getTargetConfig())
                .chunkSize(pipeline.getChunkSize())
                .defaultWriteMode(pipeline.getDefaultWriteMode())
                .ignoreExceptions(pipeline.getIgnoreExceptions())
                .maxErrorThreshold(pipeline.getMaxErrorThreshold())
                .logSourceRow(pipeline.getLogSourceRow())
                .sourcePoolSize(pipeline.getSourcePoolSize())
                .targetPoolSize(pipeline.getTargetPoolSize())
                .previewInflightRecords(pipeline.getPreviewInflightRecords())
                .pipelineMode(pipeline.getPipelineMode())
                .cdcDirectoryPath(pipeline.getCdcDirectoryPath())
                .cdcFilePattern(pipeline.getCdcFilePattern())
                .cdcStartingScn(pipeline.getCdcStartingScn())
                .cdcLogType(pipeline.getCdcLogType())
                .cdcFlushIntervalMs(pipeline.getCdcFlushIntervalMs())
                .cdcBatchSize(pipeline.getCdcBatchSize())
                .tables(tableDtos)
                .build();

        return PipelineExportDto.builder()
                .version(1)
                .pipeline(pipelineDto)
                .connections(connectionDtos)
                .build();
    }

    public PipelineImportResultDto importPipeline(PipelineExportDto exportDto) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        List<String> createdConnectionNames = new ArrayList<>();
        List<String> existingConnectionNames = new ArrayList<>();
        List<String> createdConnectionIds = new ArrayList<>();

        if (exportDto == null) {
            errors.add("Import file content cannot be empty.");
            return PipelineImportResultDto.builder().success(false).errors(errors).build();
        }
        PipelineConfigDto pipeConfig = exportDto.getPipeline();
        if (pipeConfig == null) {
            errors.add("Missing 'pipeline' section in JSON configuration.");
            return PipelineImportResultDto.builder().success(false).errors(errors).build();
        }
        if (pipeConfig.getName() == null || pipeConfig.getName().trim().isEmpty()) {
            errors.add("Pipeline 'name' is required.");
        }
        if (pipeConfig.getSourceConnectionName() == null || pipeConfig.getSourceConnectionName().trim().isEmpty()) {
            errors.add("Pipeline 'sourceConnectionName' is required.");
        }
        if (pipeConfig.getTargetConnectionName() == null || pipeConfig.getTargetConnectionName().trim().isEmpty()) {
            errors.add("Pipeline 'targetConnectionName' is required.");
        }

        String orgId = UserContext.getCurrentOrgId();
        if (pipeConfig.getName() != null && repository.findByNameAndOrgId(pipeConfig.getName().trim(), orgId).isPresent()) {
            errors.add("Pipeline with name '" + pipeConfig.getName().trim() + "' already exists.");
        }
        if (!errors.isEmpty()) {
            return PipelineImportResultDto.builder().success(false).errors(errors).warnings(warnings).build();
        }

        limitChecker.assertCanCreatePipeline(orgId, repository.findByOrgId(orgId).size());
        AppUser currentUser = entityManager.getReference(AppUser.class, UserContext.getCurrentUserId());

        Map<String, Connection> connectionMap = new HashMap<>();
        List<ConnectionConfigDto> connConfigs = exportDto.getConnections() != null ? exportDto.getConnections() : List.of();
        for (ConnectionConfigDto connDto : connConfigs) {
            if (connDto.getName() == null || connDto.getName().trim().isEmpty()) continue;
            String cName = connDto.getName().trim();
            var existingConnOpt = connectionRepository.findByNameAndOrgId(cName, orgId);
            if (existingConnOpt.isPresent()) {
                connectionMap.put(cName, existingConnOpt.get());
                existingConnectionNames.add(cName);
                warnings.add("Connection '" + cName + "' already exists. Skipped creating duplicate.");
            } else {
                limitChecker.assertCanCreateConnection(orgId, connectionRepository.findByOrgId(orgId).size());
                Connection newConn = connectionRepository.save(Connection.builder()
                        .name(cName).createdBy(currentUser).dbType(connDto.getDbType()).dbVersion(connDto.getDbVersion())
                        .host(connDto.getHost() != null ? connDto.getHost() : "localhost").port(connDto.getPort())
                        .databaseName(connDto.getDatabaseName()).schemaName(connDto.getSchemaName())
                        .username(connDto.getUsername() != null ? connDto.getUsername() : "user")
                        .encryptedPassword(EncryptionUtil.encrypt("")).extraProperties(connDto.getExtraProperties())
                        .status(ConnectionStatus.CREATED).build());
                connectionMap.put(cName, newConn);
                createdConnectionNames.add(cName);
                createdConnectionIds.add(newConn.getId());
                warnings.add("Connection '" + cName + "' was created with an empty password. Please update its password in Connections.");
            }
        }

        Connection srcConn = resolveConnection(pipeConfig.getSourceConnectionName(), pipeConfig.getSourceAdapterId(),
                "Source", orgId, connectionMap, existingConnectionNames, errors);
        Connection tgtConn = resolveConnection(pipeConfig.getTargetConnectionName(), pipeConfig.getTargetAdapterId(),
                "Target", orgId, connectionMap, existingConnectionNames, errors);

        if (!errors.isEmpty()) {
            return PipelineImportResultDto.builder()
                    .success(false).errors(errors).warnings(warnings)
                    .createdConnectionIds(createdConnectionIds)
                    .createdConnectionNames(createdConnectionNames)
                    .existingConnectionNames(existingConnectionNames).build();
        }

        Pipeline pipeline = buildImportedPipeline(pipeConfig, currentUser, srcConn, tgtConn);
        int[] counts = populateImportedTables(pipeline, pipeConfig);
        pipeline = repository.save(pipeline);
        log.info("Imported pipeline '{}' (ID: {}) with {} tables, {} mappings, {} transformations",
                pipeline.getName(), pipeline.getId(), counts[0], counts[1], counts[2]);

        return PipelineImportResultDto.builder()
                .success(true).pipelineId(pipeline.getId()).pipelineName(pipeline.getName())
                .createdConnectionNames(createdConnectionNames).existingConnectionNames(existingConnectionNames)
                .createdConnectionIds(createdConnectionIds).tablesCount(counts[0])
                .columnMappingsCount(counts[1]).transformationsCount(counts[2])
                .warnings(warnings).errors(List.of()).build();
    }

    public PipelineRollbackResultDto rollbackImport(PipelineRollbackRequest rollbackRequest) {
        if (rollbackRequest == null) {
            throw new DatashifterException("Rollback request cannot be null.");
        }
        String orgId = UserContext.getCurrentOrgId();
        String deletedPipelineId = null;
        List<String> deletedConnectionIds = new ArrayList<>();

        if (rollbackRequest.getPipelineId() != null && !rollbackRequest.getPipelineId().isBlank()) {
            repository.findById(rollbackRequest.getPipelineId()).ifPresent(p -> {
                if (p.getCreatedBy() != null && p.getCreatedBy().getOrganization() != null
                        && orgId.equals(p.getCreatedBy().getOrganization().getId())) {
                    repository.delete(p);
                }
            });
            deletedPipelineId = rollbackRequest.getPipelineId();
            log.info("Rolled back pipeline: {}", deletedPipelineId);
        }

        if (rollbackRequest.getCreatedConnectionIds() != null) {
            for (String connId : rollbackRequest.getCreatedConnectionIds()) {
                connectionRepository.findById(connId).ifPresent(c -> {
                    if (c.getCreatedBy() != null && c.getCreatedBy().getOrganization() != null
                            && orgId.equals(c.getCreatedBy().getOrganization().getId())) {
                        connectionRepository.delete(c);
                        deletedConnectionIds.add(connId);
                        log.info("Rolled back connection: {}", connId);
                    }
                });
            }
        }

        return PipelineRollbackResultDto.builder()
                .success(true).message("Successfully rolled back imported entities")
                .deletedPipelineId(deletedPipelineId).deletedConnectionIds(deletedConnectionIds).build();
    }

    private ConnectionConfigDto toConnectionConfigDto(Connection c) {
        return ConnectionConfigDto.builder()
                .name(c.getName()).dbType(c.getDbType()).dbVersion(c.getDbVersion())
                .host(c.getHost()).port(c.getPort()).databaseName(c.getDatabaseName())
                .schemaName(c.getSchemaName()).username(c.getUsername()).extraProperties(c.getExtraProperties())
                .build();
    }

    private Connection resolveConnection(String connName, String adapterId, String label, String orgId,
                                         Map<String, Connection> connectionMap, List<String> existingConnectionNames,
                                         List<String> errors) {
        if (connName != null && !connName.isBlank()) {
            String trimmed = connName.trim();
            Connection conn = connectionMap.get(trimmed);
            if (conn == null) {
                var existing = connectionRepository.findByNameAndOrgId(trimmed, orgId);
                if (existing.isPresent()) {
                    conn = existing.get();
                    connectionMap.put(trimmed, conn);
                    existingConnectionNames.add(trimmed);
                } else if (adapterId == null || adapterId.isBlank()) {
                    errors.add(label + " connection '" + trimmed + "' not found and not provided in connections list.");
                }
            }
            return conn;
        } else if (adapterId == null || adapterId.isBlank()) {
            errors.add("Either " + label.toLowerCase() + "ConnectionName or " + label.toLowerCase() + "AdapterId must be provided.");
        }
        return null;
    }

    private Pipeline buildImportedPipeline(PipelineConfigDto pipeConfig, AppUser currentUser,
                                           Connection srcConn, Connection tgtConn) {
        return Pipeline.builder()
                .name(pipeConfig.getName().trim()).description(pipeConfig.getDescription()).createdBy(currentUser)
                .sourceConnectionId(srcConn != null ? srcConn.getId() : null)
                .targetConnectionId(tgtConn != null ? tgtConn.getId() : null)
                .sourceAdapterId(pipeConfig.getSourceAdapterId()).targetAdapterId(pipeConfig.getTargetAdapterId())
                .sourceConfig(pipeConfig.getSourceConfig()).targetConfig(pipeConfig.getTargetConfig())
                .chunkSize(pipeConfig.getChunkSize() != null ? pipeConfig.getChunkSize() : 10000)
                .defaultWriteMode(pipeConfig.getDefaultWriteMode() != null ? pipeConfig.getDefaultWriteMode() : WriteMode.UPSERT)
                .ignoreExceptions(pipeConfig.getIgnoreExceptions() != null ? pipeConfig.getIgnoreExceptions() : false)
                .maxErrorThreshold(pipeConfig.getMaxErrorThreshold() != null ? pipeConfig.getMaxErrorThreshold() : 1000)
                .logSourceRow(pipeConfig.getLogSourceRow() != null ? pipeConfig.getLogSourceRow() : true)
                .sourcePoolSize(pipeConfig.getSourcePoolSize() != null ? pipeConfig.getSourcePoolSize() : 5)
                .targetPoolSize(pipeConfig.getTargetPoolSize() != null ? pipeConfig.getTargetPoolSize() : 10)
                .previewInflightRecords(pipeConfig.getPreviewInflightRecords() != null ? pipeConfig.getPreviewInflightRecords() : true)
                .pipelineMode(pipeConfig.getPipelineMode() != null ? pipeConfig.getPipelineMode() : PipelineMode.BATCH)
                .cdcDirectoryPath(pipeConfig.getCdcDirectoryPath()).cdcFilePattern(pipeConfig.getCdcFilePattern())
                .cdcStartingScn(pipeConfig.getCdcStartingScn())
                .cdcLogType(pipeConfig.getCdcLogType() != null ? pipeConfig.getCdcLogType() : "ORACLE_TRAIL")
                .cdcFlushIntervalMs(pipeConfig.getCdcFlushIntervalMs() != null ? pipeConfig.getCdcFlushIntervalMs() : 200)
                .cdcBatchSize(pipeConfig.getCdcBatchSize() != null ? pipeConfig.getCdcBatchSize() : 500)
                .status(PipelineStatus.NOT_VALIDATED).build();
    }

    private int[] populateImportedTables(Pipeline pipeline, PipelineConfigDto pipeConfig) {
        int tableCount = 0, columnMappingsCount = 0, transformationsCount = 0;
        if (pipeConfig.getTables() == null) return new int[]{0, 0, 0};

        for (PipelineTableConfigDto tDto : pipeConfig.getTables()) {
            PipelineTable pt = PipelineTable.builder()
                    .pipeline(pipeline).sourceTable(tDto.getSourceTable()).sourceSchemaSql(tDto.getSourceSchemaSql())
                    .executionOrder(tDto.getExecutionOrder() != null ? tDto.getExecutionOrder() : tableCount)
                    .mappingType(tDto.getMappingType() != null ? tDto.getMappingType() : TableMappingType.ONE_TO_ONE)
                    .build();
            tableCount++;
            if (tDto.getTargetMappings() != null) {
                for (TargetTableMappingConfigDto ttmDto : tDto.getTargetMappings()) {
                    TargetTableMapping ttm = TargetTableMapping.builder()
                            .pipelineTable(pt).targetTable(ttmDto.getTargetTable())
                            .writeMode(ttmDto.getWriteMode() != null ? ttmDto.getWriteMode() : pipeline.getDefaultWriteMode())
                            .build();
                    if (ttmDto.getColumnMappings() != null) {
                        for (ColumnMappingConfigDto cmDto : ttmDto.getColumnMappings()) {
                            ColumnMapping cm = ColumnMapping.builder()
                                    .targetTableMapping(ttm).sourceColumn(cmDto.getSourceColumn()).sourceType(cmDto.getSourceType())
                                    .targetColumn(cmDto.getTargetColumn()).targetType(cmDto.getTargetType())
                                    .mappingOrder(cmDto.getMappingOrder() != null ? cmDto.getMappingOrder() : 0)
                                    .defaultValue(cmDto.getDefaultValue()).build();
                            columnMappingsCount++;
                            if (cmDto.getTransformations() != null) {
                                for (TransformationConfigDto trDto : cmDto.getTransformations()) {
                                    cm.getTransformations().add(Transformation.builder()
                                            .columnMapping(cm).functionName(trDto.getFunctionName())
                                            .arguments(normalizeImportArguments(trDto))
                                            .executionOrder(trDto.getExecutionOrder() != null ? trDto.getExecutionOrder() : 0)
                                            .build());
                                    transformationsCount++;
                                }
                            }
                            ttm.getColumnMappings().add(cm);
                        }
                    }
                    pt.getTargetTableMappings().add(ttm);
                }
            }
            if (tDto.getFilters() != null) {
                for (FilterConfigDto fDto : tDto.getFilters()) {
                    pt.getFilters().add(Filter.builder()
                            .pipelineTable(pt).columnName(fDto.getColumnName()).operator(fDto.getOperator())
                            .value(fDto.getValue())
                            .logicalOperator(fDto.getLogicalOperator() != null ? fDto.getLogicalOperator() : LogicalOperator.AND)
                            .filterOrder(fDto.getFilterOrder() != null ? fDto.getFilterOrder() : 0).build());
                }
            }
            pipeline.getPipelineTables().add(pt);
        }
        return new int[]{tableCount, columnMappingsCount, transformationsCount};
    }

    private Object formatExportArguments(Transformation tr) {
        String rawArgs = tr.getArguments();
        if (rawArgs == null || rawArgs.isBlank()) return rawArgs;
        String trimmed = rawArgs.trim();
        if (tr.getFunctionName() == TransformFunction.UDF || (trimmed.startsWith("{") && trimmed.endsWith("}"))) {
            try {
                Map<String, Object> parsed = JSON_MAPPER.readValue(trimmed, new TypeReference<LinkedHashMap<String, Object>>() {});
                parsed.remove("udfId");
                return parsed;
            } catch (Exception e) {
                log.warn("Failed to parse transformation arguments as JSON on export: {}", e.getMessage());
            }
        }
        return rawArgs;
    }

    private String normalizeImportArguments(TransformationConfigDto trDto) {
        Object rawArgs = trDto.getArguments();
        if (rawArgs == null) return null;
        if (rawArgs instanceof Map<?, ?> mapArgs) {
            Map<String, Object> cleaned = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : mapArgs.entrySet()) {
                String key = String.valueOf(entry.getKey());
                if (!"udfId".equals(key)) cleaned.put(key, entry.getValue());
            }
            try {
                return JSON_MAPPER.writeValueAsString(cleaned);
            } catch (Exception e) {
                throw new DatashifterException("Invalid transformation arguments JSON: " + e.getMessage(), e);
            }
        }
        if (rawArgs instanceof String strArgs) return sanitizeTransformationArguments(trDto.getFunctionName(), strArgs);
        try {
            return JSON_MAPPER.writeValueAsString(rawArgs);
        } catch (Exception e) {
            return String.valueOf(rawArgs);
        }
    }

    private String sanitizeTransformationArguments(TransformFunction fn, String rawArgs) {
        if (rawArgs == null || rawArgs.isBlank()) return rawArgs;
        String trimmed = rawArgs.trim();
        if (fn == TransformFunction.UDF || (trimmed.startsWith("{") && trimmed.endsWith("}"))) {
            try {
                Map<String, Object> parsed = JSON_MAPPER.readValue(trimmed, new TypeReference<LinkedHashMap<String, Object>>() {});
                parsed.remove("udfId");
                return JSON_MAPPER.writeValueAsString(parsed);
            } catch (Exception ignored) {}
        }
        return rawArgs;
    }
}
