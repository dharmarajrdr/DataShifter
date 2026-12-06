package com.datashifter.pipeline.services.implementations;

import com.datashifter.common.dtos.WorkflowDtos.DataValidationResultDto;
import com.datashifter.common.dtos.WorkflowDtos.DataValidationTestCaseDto;
import com.datashifter.common.enums.DatabaseType;
import com.datashifter.common.models.Connection;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.repositories.CommonConnectionRepository;
import com.datashifter.common.utils.EncryptionUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class WorkflowDataValidationService {

    private static final Pattern FORBIDDEN_SQL_PATTERN = Pattern.compile(
            "(?i)(;|--|/\\*|\\b(INSERT|UPDATE|DELETE|DROP|ALTER|TRUNCATE|CREATE|EXEC|EXECUTE|MERGE|GRANT|REVOKE)\\b)"
    );
    private static final Pattern SAFE_TABLE_PATTERN = Pattern.compile("^[a-zA-Z0-9_.$\"]+$");

    private final CommonConnectionRepository connectionRepository;

    /**
     * Validates that test cases have valid table names, safe WHERE clauses, and unique (sourceTable, sourceWhere, targetTable, targetWhere) combinations.
     */
    public void validateTestCases(List<DataValidationTestCaseDto> testCases) {
        if (testCases == null || testCases.isEmpty()) {
            return;
        }
        Set<String> seenKeys = new HashSet<>();
        for (DataValidationTestCaseDto tc : testCases) {
            if (tc.getTitle() == null || tc.getTitle().isBlank()) {
                throw new IllegalArgumentException("Data validation test case title is required.");
            }
            if (tc.getSourceTable() == null || tc.getSourceTable().isBlank()) {
                throw new IllegalArgumentException("Source table is required for test case: " + tc.getTitle());
            }
            if (tc.getTargetTable() == null || tc.getTargetTable().isBlank()) {
                throw new IllegalArgumentException("Target table is required for test case: " + tc.getTitle());
            }
            validateTableIdentifier(tc.getSourceTable(), "Source table");
            validateTableIdentifier(tc.getTargetTable(), "Target table");
            validateWhereClause(tc.getSourceWhere(), "Source WHERE clause");
            validateWhereClause(tc.getTargetWhere(), "Target WHERE clause");

            String key = buildUniquenessKey(tc);
            if (!seenKeys.add(key)) {
                throw new IllegalArgumentException(
                        "Duplicate data validation test case: the same source and target table/filter pair already exists (" + tc.getTitle() + ")."
                );
            }
        }
    }

    public List<DataValidationResultDto> executeTestCases(Pipeline sourcePipeline, List<DataValidationTestCaseDto> testCases) {
        if (testCases == null || testCases.isEmpty()) {
            return List.of();
        }
        Connection sourceConn = sourcePipeline.getSourceConnectionId() != null
                ? connectionRepository.findById(sourcePipeline.getSourceConnectionId()).orElse(null)
                : null;
        Connection targetConn = sourcePipeline.getTargetConnectionId() != null
                ? connectionRepository.findById(sourcePipeline.getTargetConnectionId()).orElse(null)
                : null;

        List<DataValidationResultDto> results = new ArrayList<>();
        for (DataValidationTestCaseDto tc : testCases) {
            Long sourceCount = null;
            Long targetCount = null;
            String errorMsg = null;
            boolean passed = false;

            try {
                if (sourceConn == null) {
                    throw new IllegalStateException("Source connection not found for pipeline " + sourcePipeline.getId());
                }
                if (targetConn == null) {
                    throw new IllegalStateException("Target connection not found for pipeline " + sourcePipeline.getId());
                }
                sourceCount = executeCountQuery(sourceConn, tc.getSourceTable(), tc.getSourceWhere());
                targetCount = executeCountQuery(targetConn, tc.getTargetTable(), tc.getTargetWhere());
                passed = Objects.equals(sourceCount, targetCount);
            } catch (Exception ex) {
                log.error("Data validation test case '{}' failed with error: {}", tc.getTitle(), ex.getMessage());
                errorMsg = ex.getMessage();
                passed = false;
            }

            results.add(DataValidationResultDto.builder()
                    .testCaseId(tc.getId())
                    .title(tc.getTitle())
                    .sourceTable(tc.getSourceTable())
                    .targetTable(tc.getTargetTable())
                    .sourceCount(sourceCount)
                    .targetCount(targetCount)
                    .passed(passed)
                    .errorMessage(errorMsg)
                    .executedAt(Instant.now().toString())
                    .build());
        }
        return results;
    }

    private long executeCountQuery(Connection conn, String tableName, String whereClause) throws Exception {
        String qualifiedTable = qualifyTable(conn, tableName.trim());
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM ").append(qualifiedTable);
        if (whereClause != null && !whereClause.isBlank()) {
            String trimmedWhere = whereClause.trim();
            if (trimmedWhere.toUpperCase().startsWith("WHERE ")) {
                trimmedWhere = trimmedWhere.substring(6).trim();
            }
            if (!trimmedWhere.isEmpty()) {
                sql.append(" WHERE ").append(trimmedWhere);
            }
        }

        String jdbcUrl = buildJdbcUrl(conn);
        String password = conn.getEncryptedPassword() != null
                ? EncryptionUtil.decrypt(conn.getEncryptedPassword())
                : "";

        try (java.sql.Connection jdbcConn = DriverManager.getConnection(jdbcUrl, conn.getUsername(), password);
             PreparedStatement ps = jdbcConn.prepareStatement(sql.toString());
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return rs.getLong(1);
            }
            return 0L;
        }
    }

    private String qualifyTable(Connection conn, String tableName) {
        if (tableName.contains(".")) {
            return tableName;
        }
        if (conn.getSchemaName() != null && !conn.getSchemaName().isBlank()) {
            return conn.getSchemaName().trim() + "." + tableName;
        }
        return tableName;
    }

    private String buildJdbcUrl(Connection conn) {
        DatabaseType type = conn.getDbType();
        String host = conn.getHost();
        Integer port = conn.getPort();
        String db = conn.getDatabaseName();
        return switch (type) {
            case POSTGRESQL -> String.format("jdbc:postgresql://%s:%d/%s", host, port != null ? port : 5432, db);
            case ORACLE -> String.format("jdbc:oracle:thin:@//%s:%d/%s", host, port != null ? port : 1521, db);
            default -> throw new IllegalArgumentException("Unsupported database type for data validation: " + type);
        };
    }

    private void validateTableIdentifier(String table, String fieldName) {
        if (!SAFE_TABLE_PATTERN.matcher(table.trim()).matches()) {
            throw new IllegalArgumentException(fieldName + " contains invalid characters: " + table);
        }
    }

    private void validateWhereClause(String where, String fieldName) {
        if (where == null || where.isBlank()) {
            return;
        }
        if (FORBIDDEN_SQL_PATTERN.matcher(where).find()) {
            throw new IllegalArgumentException(fieldName + " contains disallowed SQL keywords or characters.");
        }
    }

    private String buildUniquenessKey(DataValidationTestCaseDto tc) {
        return normalize(tc.getSourceTable()).toLowerCase() + "|"
                + normalizeWhere(tc.getSourceWhere()) + "|"
                + normalize(tc.getTargetTable()).toLowerCase() + "|"
                + normalizeWhere(tc.getTargetWhere());
    }

    private String normalize(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ");
    }

    private String normalizeWhere(String w) {
        String n = normalize(w);
        if (n.toUpperCase().startsWith("WHERE ")) {
            n = n.substring(6).trim();
        }
        return n.toLowerCase();
    }
}
