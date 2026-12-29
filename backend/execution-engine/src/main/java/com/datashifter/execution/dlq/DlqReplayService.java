package com.datashifter.execution.dlq;

import com.datashifter.adapter.sdk.AdapterConfig;
import com.datashifter.adapter.sdk.DataWriter;
import com.datashifter.adapter.sdk.WriteMode;
import com.datashifter.adapter.sdk.WriteResult;
import com.datashifter.common.enums.DlqStatus;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.models.Connection;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.models.PipelineTable;
import com.datashifter.common.models.TargetTableMapping;
import com.datashifter.execution.adapters.AdapterExecutionBridge;
import com.datashifter.execution.adapters.AdapterExecutionManager;
import com.datashifter.execution.repositories.ExecutionConnectionRepository;
import com.datashifter.execution.repositories.ExecutionDlqEventRepository;
import com.datashifter.execution.repositories.ExecutionPipelineRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Replays DLQ events against the pipeline's configured target adapter and table configuration.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DlqReplayService {

    private static final TypeReference<Map<String, Object>> MAP_TYPE_REF = new TypeReference<>() {};

    private final ExecutionPipelineRepository pipelineRepository;
    private final ExecutionConnectionRepository connectionRepository;
    private final ExecutionDlqEventRepository dlqEventRepository;
    private final AdapterExecutionManager adapterExecutionManager;
    private final AdapterExecutionBridge adapterExecutionBridge;
    private final ObjectMapper objectMapper;
    private final StringRedisTemplate stringRedisTemplate;

    /**
     * Replays a batch of DLQ events synchronously against the target database.
     */
    @Transactional(readOnly = true)
    public ReplayResponse replay(ReplayRequest request) {
        if (request == null || request.getPipelineId() == null) {
            throw new IllegalArgumentException("pipelineId is required for DLQ replay");
        }

        Pipeline pipeline = pipelineRepository.findByIdWithFullGraph(request.getPipelineId())
                .orElseThrow(() -> new DatashifterException("Pipeline not found: " + request.getPipelineId()));

        AdapterConfig adapterConfig = buildAdapterConfig(pipeline);
        DataWriter writer = adapterExecutionManager.getWriter(pipeline.getTargetAdapterId(), adapterConfig);

        List<UUID> succeededIds = new ArrayList<>();
        List<FailedEvent> failed = new ArrayList<>();

        List<ReplayEventItem> events = request.getEvents() != null ? request.getEvents() : List.of();
        for (ReplayEventItem event : events) {
            try {
                TargetTableMapping ttm = resolveTargetTableMapping(pipeline, event.getTargetTable());
                String targetTable = event.getTargetTable() != null && !event.getTargetTable().isBlank()
                        ? event.getTargetTable()
                        : (ttm != null ? ttm.getTargetTable() : null);
                WriteMode writeMode = resolveWriteMode(ttm != null && ttm.getWriteMode() != null ? ttm.getWriteMode().name() : null);
                String primaryKeyColumn = null;

                Map<String, Object> row = objectMapper.readValue(event.getPayloadJson(), MAP_TYPE_REF);
                WriteResult result = adapterExecutionBridge.writeBatch(
                        writer, adapterConfig, targetTable, List.of(row), writeMode, primaryKeyColumn);

                if (result != null && result.getFailureCount() > 0) {
                    String errMsg = extractFailureMessage(result, targetTable);
                    failed.add(new FailedEvent(event.getId(), errMsg));
                } else {
                    succeededIds.add(event.getId());
                }
            } catch (Exception ex) {
                log.warn("DLQ replay failed for event {}: {}", event.getId(), ex.getMessage());
                failed.add(new FailedEvent(event.getId(), ex.getMessage()));
            }
        }

        return ReplayResponse.builder()
                .succeededIds(succeededIds)
                .failed(failed)
                .build();
    }

    /**
     * Async Kafka consumer for DLQ replay batches.
     */
    @KafkaListener(topics = "datashifter.dlq.replay", groupId = "execution-engine-dlq-replay")
    @Transactional
    @KafkaListener(
            topics = "datashifter.dlq.replay",
            groupId = "execution-engine-dlq-replay",
            properties = {
                    "spring.json.use.type.headers=false",
                    "spring.json.value.default.type=java.util.LinkedHashMap"
            }
    )
    public void onReplayBatch(Map<String, Object> payload) {
        String pipelineId = null;
        try {
            ReplayRequest request = objectMapper.convertValue(payload, ReplayRequest.class);
            pipelineId = request != null ? request.getPipelineId() : null;
            ReplayResponse response = replay(request);

            for (UUID id : response.getSucceededIds()) {
                dlqEventRepository.findById(id).ifPresent(event -> {
                    event.setStatus(DlqStatus.REPROCESSED);
                    event.setRetryCount(event.getRetryCount() + 1);
                    dlqEventRepository.save(event);
                });
            }

            for (FailedEvent failedEvent : response.getFailed()) {
                dlqEventRepository.findById(failedEvent.getId()).ifPresent(event -> {
                    event.setStatus(DlqStatus.FAILED);
                    event.setRetryCount(event.getRetryCount() + 1);
                    dlqEventRepository.save(event);
                });
            }
        } catch (Exception ex) {
            log.error("Failed to process DLQ replay batch from Kafka: {}", ex.getMessage(), ex);
        } finally {
            if (pipelineId != null) {
                stringRedisTemplate.delete("dlq:replay:active:" + pipelineId);
            }
        }
    }

    private AdapterConfig buildAdapterConfig(Pipeline pipeline) {
        AdapterConfig baseConfig = adapterExecutionManager.parseConfig(pipeline.getTargetConfig());
        if (pipeline.getTargetConnectionId() == null) {
            return baseConfig;
        }
        Connection conn = connectionRepository.findById(pipeline.getTargetConnectionId()).orElse(null);
        if (conn == null) {
            return baseConfig;
        }
        Map<String, Object> enriched = new HashMap<>(baseConfig.getProperties());
        if (conn.getHost() != null) enriched.put("host", conn.getHost());
        if (conn.getDatabaseName() != null) enriched.put("databaseName", conn.getDatabaseName());
        return new AdapterConfig(enriched);
    }

    private TargetTableMapping resolveTargetTableMapping(Pipeline pipeline, String targetTable) {
        if (pipeline.getPipelineTables() == null) {
            return null;
        }
        TargetTableMapping first = null;
        for (PipelineTable pt : pipeline.getPipelineTables()) {
            if (pt.getTargetTableMappings() == null) continue;
            for (TargetTableMapping ttm : pt.getTargetTableMappings()) {
                if (first == null) first = ttm;
                if (targetTable != null && targetTable.equals(ttm.getTargetTable())) {
                    return ttm;
                }
            }
        }
        return first;
    }

    private WriteMode resolveWriteMode(String writeMode) {
        String modeStr = writeMode != null ? writeMode.toUpperCase() : "INSERT_ONLY";
        return switch (modeStr) {
            case "UPSERT" -> WriteMode.UPSERT;
            case "UPDATE_ONLY" -> WriteMode.UPDATE_ONLY;
            case "REPLACE", "OVERWRITE", "TRUNCATE_INSERT" -> WriteMode.REPLACE;
            case "INSERT_IGNORE" -> WriteMode.INSERT_IGNORE;
            default -> WriteMode.INSERT_ONLY;
        };
    }

    private String extractFailureMessage(WriteResult result, String targetTable) {
        if (result.getFailedRecords() != null && !result.getFailedRecords().isEmpty()) {
            String msg = result.getFailedRecords().get(0).getErrorMessage();
            if (msg != null && !msg.isBlank()) {
                return msg;
            }
        }
        return "Target adapter write failed for table " + targetTable;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReplayRequest {
        private String pipelineId;
        private List<ReplayEventItem> events;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReplayEventItem {
        private UUID id;
        private String targetTable;
        private String payloadJson;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ReplayResponse {
        private List<UUID> succeededIds;
        private List<FailedEvent> failed;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class FailedEvent {
        private UUID id;
        private String errorMessage;
    }
}
