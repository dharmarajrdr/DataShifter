package com.datashifter.status.service;

import com.github.dockerjava.api.model.Statistics;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

@Component
public class StatusMapper {

    public static final String STATUS_RUNNING = "running";
    public static final String STATUS_STARTED = "started";
    public static final String STATUS_STARTING = "starting";
    public static final String STATUS_STOPPED = "stopped";
    public static final String STATUS_CRASHED = "crashed";

    public static final String GROUP_APP = "app";
    public static final String GROUP_INFRA = "infra";

    private static final long RECENTLY_STARTED_SECONDS = 30L;

    private static final Set<String> INFRA_KEYWORDS = Set.of(
            "postgres", "kafka", "zookeeper", "redis", "minio",
            "prometheus", "grafana", "jaeger", "elasticsearch", "kibana",
            "pgadmin", "kafka-ui", "schema-registry", "nginx", "traefik",
            "rabbitmq", "mongo", "mysql"
    );

    /**
     * Maps Docker container state, exit code, health status, and start timestamp
     * to one of the 5 allowed statuses: running, started, starting, stopped, crashed.
     */
    public String mapStatus(String state, Long exitCode, String healthStatus, Instant startedAt, Instant now) {
        if (state == null) {
            return STATUS_STOPPED;
        }
        String normalizedState = state.trim().toLowerCase();

        if ("exited".equals(normalizedState) || "dead".equals(normalizedState)) {
            if (exitCode != null && exitCode != 0L) {
                return STATUS_CRASHED;
            }
            return STATUS_STOPPED;
        }

        if ("created".equals(normalizedState) || "restarting".equals(normalizedState)) {
            return STATUS_STARTING;
        }

        if (healthStatus != null && "starting".equalsIgnoreCase(healthStatus.trim())) {
            return STATUS_STARTING;
        }

        if ("running".equals(normalizedState)) {
            if (startedAt != null && now != null) {
                long secondsSinceStart = Duration.between(startedAt, now).getSeconds();
                if (secondsSinceStart >= 0 && secondsSinceStart < RECENTLY_STARTED_SECONDS) {
                    return STATUS_STARTED;
                }
            }
            return STATUS_RUNNING;
        }

        return STATUS_STOPPED;
    }

    public String determineGroup(String containerName) {
        if (containerName == null) {
            return GROUP_APP;
        }
        String lower = containerName.toLowerCase();
        for (String keyword : INFRA_KEYWORDS) {
            if (lower.contains(keyword)) {
                return GROUP_INFRA;
            }
        }
        return GROUP_APP;
    }

    public String formatUptime(Instant startedAt, Instant now, String mappedStatus) {
        if (STATUS_STOPPED.equals(mappedStatus) || STATUS_CRASHED.equals(mappedStatus) || startedAt == null || now == null) {
            return "0s";
        }
        Duration duration = Duration.between(startedAt, now);
        if (duration.isNegative()) {
            return "0s";
        }
        long days = duration.toDays();
        long hours = duration.toHoursPart();
        long minutes = duration.toMinutesPart();
        long seconds = duration.toSecondsPart();

        if (days > 0) {
            return String.format("%dd %dh %dm", days, hours, minutes);
        }
        if (hours > 0) {
            return String.format("%dh %dm %ds", hours, minutes, seconds);
        }
        if (minutes > 0) {
            return String.format("%dm %ds", minutes, seconds);
        }
        return String.format("%ds", seconds);
    }

    public double calculateCpuPercent(Statistics stats) {
        if (stats == null || stats.getCpuStats() == null || stats.getPreCpuStats() == null) {
            return 0.0;
        }
        Long totalUsage = stats.getCpuStats().getCpuUsage() != null
                ? stats.getCpuStats().getCpuUsage().getTotalUsage() : null;
        Long preTotalUsage = stats.getPreCpuStats().getCpuUsage() != null
                ? stats.getPreCpuStats().getCpuUsage().getTotalUsage() : null;
        Long systemUsage = stats.getCpuStats().getSystemCpuUsage();
        Long preSystemUsage = stats.getPreCpuStats().getSystemCpuUsage();

        if (totalUsage == null || preTotalUsage == null || systemUsage == null || preSystemUsage == null) {
            return 0.0;
        }

        long cpuDelta = totalUsage - preTotalUsage;
        long systemDelta = systemUsage - preSystemUsage;
        if (cpuDelta <= 0 || systemDelta <= 0) {
            return 0.0;
        }

        Long onlineCpus = stats.getCpuStats().getOnlineCpus();
        long cpuCount = (onlineCpus != null && onlineCpus > 0) ? onlineCpus : 1L;
        double percent = ((double) cpuDelta / (double) systemDelta) * cpuCount * 100.0;
        return Math.round(percent * 100.0) / 100.0;
    }

    public double calculateMemoryMb(Statistics stats) {
        if (stats == null || stats.getMemoryStats() == null || stats.getMemoryStats().getUsage() == null) {
            return 0.0;
        }
        long usageBytes = stats.getMemoryStats().getUsage();
        double mb = usageBytes / (1024.0 * 1024.0);
        return Math.round(mb * 100.0) / 100.0;
    }
}
