package com.datashifter.status.model;

public record ServiceStatusDto(
        String name,
        Integer port,
        String status,
        String uptime,
        Double cpuPercent,
        Double memoryMb,
        String group
) {
}
