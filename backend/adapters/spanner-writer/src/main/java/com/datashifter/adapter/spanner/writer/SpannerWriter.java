package com.datashifter.adapter.spanner.writer;

import com.datashifter.adapter.sdk.*;
import com.google.auth.oauth2.ServiceAccountCredentials;
import com.google.cloud.Timestamp;
import com.google.cloud.spanner.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

public class SpannerWriter implements DataWriter {

    private static final Logger log = LoggerFactory.getLogger(SpannerWriter.class);
    private static final int MUTATION_BATCH_SIZE = 400;

    private Spanner spanner;
    private DatabaseClient databaseClient;
    private final Map<String, Map<String, String>> tableColumnTypes = new java.util.concurrent.ConcurrentHashMap<>();

    @Override
    public void init(AdapterConfig config) {
        try {
            String host = config.getString("host");
            String[] parts = host != null ? host.split("/") : new String[0];
            String projectId;
            String instanceId;
            if (parts.length >= 4 && "projects".equals(parts[0]) && "instances".equals(parts[2])) {
                projectId = parts[1];
                instanceId = parts[3];
            } else if (parts.length == 2) {
                projectId = parts[0];
                instanceId = parts[1];
            } else {
                throw new IllegalArgumentException("Invalid Spanner host format: " + host);
            }

            SpannerOptions.Builder builder = SpannerOptions.newBuilder().setProjectId(projectId);
            SpannerStrategyFactory.getStrategy(config.getString("spannerMode"), config.getString("emulatorHost"))
                    .configure(builder, config.getString("password"));

            String dbName = config.getString("databaseName");
            this.spanner = builder.build().getService();
            this.databaseClient = spanner.getDatabaseClient(DatabaseId.of(projectId, instanceId, dbName));
            log.info("Initialized SpannerWriter: project={}, instance={}, database={}",
                    projectId, instanceId, dbName);
        } catch (Exception e) {
            throw new RuntimeException("Failed to initialize SpannerWriter: " + e.getMessage(), e);
        }
    }

    @Override
    public WriteResult writeBatch(AdapterConfig config, String tableName, List<DataRecord> records,
                                  WriteMode writeMode, String primaryKeyColumn) {
        if (records == null || records.isEmpty()) {
            return WriteResult.success(0);
        }
        if (databaseClient == null) {
            init(config);
        }

        int totalWritten = 0;
        Map<String, String> colTypes = getColumnTypes(tableName);
        List<Mutation> batch = new ArrayList<>(MUTATION_BATCH_SIZE);

        for (DataRecord rec : records) {
            Map<String, Object> fields = rec.getData();
            if (fields == null || fields.isEmpty()) continue;

            Mutation.WriteBuilder mb = switch (writeMode) {
                case INSERT_ONLY, INSERT_IGNORE -> Mutation.newInsertBuilder(tableName);
                case UPDATE_ONLY -> Mutation.newUpdateBuilder(tableName);
                default -> Mutation.newInsertOrUpdateBuilder(tableName);
            };

            for (Map.Entry<String, Object> entry : fields.entrySet()) {
                bindField(mb, entry.getKey(), entry.getValue(), colTypes.get(entry.getKey().toUpperCase()));
            }
            batch.add(mb.build());

            if (batch.size() >= MUTATION_BATCH_SIZE) {
                databaseClient.write(batch);
                totalWritten += batch.size();
                batch.clear();
            }
        }

        if (!batch.isEmpty()) {
            databaseClient.write(batch);
            totalWritten += batch.size();
        }

        return WriteResult.success(totalWritten);
    }

    private Map<String, String> getColumnTypes(String tableName) {
        return tableColumnTypes.computeIfAbsent(tableName, t -> {
            Map<String, String> map = new HashMap<>();
            Statement stmt = Statement.newBuilder(
                    "SELECT COLUMN_NAME, SPANNER_TYPE FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_NAME = @t")
                    .bind("t").to(t)
                    .build();
            try (ResultSet rs = databaseClient.singleUse().executeQuery(stmt)) {
                while (rs.next()) {
                    map.put(rs.getString(0).toUpperCase(), rs.getString(1).toUpperCase());
                }
            }
            return map;
        });
    }

    private void bindField(Mutation.WriteBuilder mb, String col, Object val, String spannerType) {
        if (val == null) {
            mb.set(col).to((String) null);
            return;
        }
        if (spannerType != null) {
            if (spannerType.startsWith("INT64")) {
                long l = (val instanceof Number n) ? n.longValue()
                        : (val instanceof Boolean b) ? (b ? 1L : 0L)
                        : Long.parseLong(val.toString().trim());
                mb.set(col).to(l);
                return;
            }
            if (spannerType.startsWith("FLOAT64")) {
                double d = (val instanceof Number n) ? n.doubleValue()
                        : (val instanceof Boolean b) ? (b ? 1.0 : 0.0)
                        : Double.parseDouble(val.toString().trim());
                mb.set(col).to(d);
                return;
            }
            if (spannerType.startsWith("BOOL")) {
                boolean b = (val instanceof Boolean bl) ? bl
                        : (val instanceof Number n) ? n.intValue() != 0
                        : Boolean.parseBoolean(val.toString().trim());
                mb.set(col).to(b);
                return;
            }
            if (spannerType.startsWith("TIMESTAMP")) {
                if (val instanceof java.sql.Timestamp ts) {
                    mb.set(col).to(Timestamp.of(ts));
                } else if (val instanceof Instant inst) {
                    mb.set(col).to(Timestamp.ofTimeSecondsAndNanos(inst.getEpochSecond(), inst.getNano()));
                } else {
                    mb.set(col).to(Timestamp.parseTimestamp(val.toString().trim()));
                }
                return;
            }
            if (spannerType.startsWith("DATE")) {
                if (val instanceof java.sql.Date d) {
                    LocalDate ld = d.toLocalDate();
                    mb.set(col).to(com.google.cloud.Date.fromYearMonthDay(ld.getYear(), ld.getMonthValue(), ld.getDayOfMonth()));
                } else {
                    mb.set(col).to(com.google.cloud.Date.parseDate(val.toString().trim()));
                }
                return;
            }
            if (spannerType.startsWith("NUMERIC")) {
                mb.set(col).to(new java.math.BigDecimal(val.toString().trim()));
                return;
            }
            if (spannerType.startsWith("BYTES")) {
                if (val instanceof byte[] bytes) {
                    mb.set(col).to(com.google.cloud.ByteArray.copyFrom(bytes));
                } else {
                    mb.set(col).to(com.google.cloud.ByteArray.copyFrom(val.toString()));
                }
                return;
            }
            if (spannerType.startsWith("JSON")) {
                mb.set(col).to(com.google.cloud.spanner.Value.json(val.toString()));
                return;
            }
            if (spannerType.startsWith("STRING")) {
                mb.set(col).to(val.toString());
                return;
            }
        }
        if (val instanceof Boolean b) {
            mb.set(col).to(b);
        } else if (val instanceof Integer i) {
            mb.set(col).to(i.longValue());
        } else if (val instanceof Long l) {
            mb.set(col).to(l);
        } else if (val instanceof Float f) {
            mb.set(col).to(f.doubleValue());
        } else if (val instanceof Double d) {
            mb.set(col).to(d);
        } else if (val instanceof BigDecimal bd) {
            mb.set(col).to(bd.doubleValue());
        } else if (val instanceof java.sql.Timestamp ts) {
            mb.set(col).to(Timestamp.of(ts));
        } else if (val instanceof Instant inst) {
            mb.set(col).to(Timestamp.ofTimeSecondsAndNanos(inst.getEpochSecond(), inst.getNano()));
        } else if (val instanceof java.sql.Date d) {
            LocalDate ld = d.toLocalDate();
            mb.set(col).to(com.google.cloud.Date.fromYearMonthDay(ld.getYear(), ld.getMonthValue(), ld.getDayOfMonth()));
        } else {
            mb.set(col).to(val.toString());
        }
    }

    @Override
    public void close() {
        if (spanner != null) {
            try {
                spanner.close();
            } catch (Exception e) {
                log.warn("Error closing SpannerWriter: {}", e.getMessage());
            }
        }
    }
}
