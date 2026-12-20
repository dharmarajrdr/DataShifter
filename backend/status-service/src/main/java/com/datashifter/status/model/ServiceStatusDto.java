package com.datashifter.status.model;

public record ServiceStatusDto(
        String name,
        Integer port,
        String status,
        String uptime,
        String group
) {
}
