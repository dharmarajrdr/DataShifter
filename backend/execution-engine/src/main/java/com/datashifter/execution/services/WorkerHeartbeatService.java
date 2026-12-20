package com.datashifter.execution.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Publishes worker node heartbeats with JVM/OS metrics to Redis and optionally pipeline-service.
 */
@Service
@Slf4j
public class WorkerHeartbeatService {

    public static final String WORKER_HEARTBEAT_PREFIX = "worker:heartbeat:";

    public enum ExecutionMode {
        PULL,
        PUSH
    }

    public record HeartbeatPayload(
            String nodeId,
            String deploymentGroupId,
            ExecutionMode executionMode,
            double cpuUsage,
            long freeMemoryMb,
            long totalMemoryMb,
            int activePipelines,
            Instant timestamp
    ) {}

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate;

    @Getter
    private final String nodeId;
    @Getter
    private final String deploymentGroupId;
    @Getter
    private final ExecutionMode executionMode;
    @Getter
    private final long heartbeatIntervalMs;
    @Getter
    private final long leaseTtlMs;
    private final String pipelineServiceUrl;

    private final AtomicInteger activePipelines = new AtomicInteger(0);

    @Autowired
    public WorkerHeartbeatService(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            @Value("${datashifter.worker.node-id:${HOSTNAME:worker-1}}") String nodeId,
            @Value("${datashifter.worker.deployment-group-id:default}") String deploymentGroupId,
            @Value("${datashifter.worker.execution-mode:PULL}") ExecutionMode executionMode,
            @Value("${datashifter.worker.heartbeat-interval-ms:5000}") long heartbeatIntervalMs,
            @Value("${datashifter.worker.lease-ttl-ms:15000}") long leaseTtlMs,
            @Value("${datashifter.pipeline-service.url:}") String pipelineServiceUrl) {
        this(redisTemplate, objectMapper, new RestTemplate(), nodeId, deploymentGroupId,
                executionMode, heartbeatIntervalMs, leaseTtlMs, pipelineServiceUrl);
    }

    WorkerHeartbeatService(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            RestTemplate restTemplate,
            String nodeId,
            String deploymentGroupId,
            ExecutionMode executionMode,
            long heartbeatIntervalMs,
            long leaseTtlMs,
            String pipelineServiceUrl) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.restTemplate = restTemplate;
        this.nodeId = nodeId;
        this.deploymentGroupId = deploymentGroupId;
        this.executionMode = executionMode;
        this.heartbeatIntervalMs = heartbeatIntervalMs;
        this.leaseTtlMs = leaseTtlMs;
        this.pipelineServiceUrl = pipelineServiceUrl;
    }

    @Scheduled(fixedRateString = "${datashifter.worker.heartbeat-interval-ms:5000}")
    public void publishHeartbeat() {
        HeartbeatPayload payload = collectMetrics();
        try {
            String json = objectMapper.writeValueAsString(payload);
            redisTemplate.opsForValue().set(
                    WORKER_HEARTBEAT_PREFIX + nodeId,
                    json,
                    Duration.ofMillis(leaseTtlMs)
            );
        } catch (Exception e) {
            log.error("Failed to publish worker heartbeat to Redis for node {}: {}", nodeId, e.getMessage());
        }

        if (pipelineServiceUrl != null && !pipelineServiceUrl.isBlank()) {
            try {
                String url = pipelineServiceUrl.replaceAll("/+$", "")
                        + "/api/v1/worker-nodes/" + nodeId + "/heartbeat";
                restTemplate.postForEntity(url, payload, Void.class);
            } catch (Exception e) {
                log.warn("Failed to send worker heartbeat to pipeline-service for node {}: {}", nodeId, e.getMessage());
            }
        }
    }

    public HeartbeatPayload collectMetrics() {
        Runtime runtime = Runtime.getRuntime();
        long freeMemoryMb = runtime.freeMemory() / (1024 * 1024);
        long totalMemoryMb = runtime.totalMemory() / (1024 * 1024);
        double cpuUsage = readCpuUsage();

        return new HeartbeatPayload(
                nodeId,
                deploymentGroupId,
                executionMode,
                cpuUsage,
                freeMemoryMb,
                totalMemoryMb,
                activePipelines.get(),
                Instant.now()
        );
    }

    public int incrementActivePipelines() {
        return activePipelines.incrementAndGet();
    }

    public int decrementActivePipelines() {
        return activePipelines.updateAndGet(current -> Math.max(0, current - 1));
    }

    public int getActivePipelines() {
        return activePipelines.get();
    }

    private double readCpuUsage() {
        OperatingSystemMXBean osBean = ManagementFactory.getOperatingSystemMXBean();
        if (osBean instanceof com.sun.management.OperatingSystemMXBean sunBean) {
            double cpuLoad = sunBean.getCpuLoad();
            if (cpuLoad >= 0.0) {
                return cpuLoad;
            }
        }
        double loadAvg = osBean.getSystemLoadAverage();
        return loadAvg >= 0.0 ? loadAvg : 0.0;
    }
}
