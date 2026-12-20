package com.datashifter.status.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StatusMapperTest {

    private final StatusMapper mapper = new StatusMapper();

    @Test
    void exitedWithNonZeroExitCodeMapsToCrashed() {
        Instant now = Instant.now();
        assertEquals(StatusMapper.STATUS_CRASHED, mapper.mapStatus("exited", 1L, null, now.minusSeconds(60), now));
        assertEquals(StatusMapper.STATUS_CRASHED, mapper.mapStatus("dead", 137L, null, now.minusSeconds(60), now));
    }

    @Test
    void exitedWithZeroExitCodeMapsToStopped() {
        Instant now = Instant.now();
        assertEquals(StatusMapper.STATUS_STOPPED, mapper.mapStatus("exited", 0L, null, now.minusSeconds(60), now));
        assertEquals(StatusMapper.STATUS_STOPPED, mapper.mapStatus("exited", null, null, now.minusSeconds(60), now));
    }

    @Test
    void createdRestartingOrHealthStartingMapsToStarting() {
        Instant now = Instant.now();
        assertEquals(StatusMapper.STATUS_STARTING, mapper.mapStatus("created", null, null, null, now));
        assertEquals(StatusMapper.STATUS_STARTING, mapper.mapStatus("restarting", null, null, null, now));
        assertEquals(StatusMapper.STATUS_STARTING, mapper.mapStatus("running", null, "starting", now.minusSeconds(60), now));
    }

    @Test
    void runningLessThan30SecondsMapsToStarted() {
        Instant now = Instant.now();
        assertEquals(StatusMapper.STATUS_STARTED, mapper.mapStatus("running", 0L, "healthy", now.minusSeconds(10), now));
        assertEquals(StatusMapper.STATUS_STARTED, mapper.mapStatus("running", 0L, null, now.minusSeconds(29), now));
    }

    @Test
    void running30SecondsOrMoreMapsToRunning() {
        Instant now = Instant.now();
        assertEquals(StatusMapper.STATUS_RUNNING, mapper.mapStatus("running", 0L, "healthy", now.minusSeconds(30), now));
        assertEquals(StatusMapper.STATUS_RUNNING, mapper.mapStatus("running", 0L, null, now.minusSeconds(300), now));
    }

    @Test
    void determineGroupClassifiesInfraAndApp() {
        assertEquals(StatusMapper.GROUP_INFRA, mapper.determineGroup("datashifter-postgres"));
        assertEquals(StatusMapper.GROUP_INFRA, mapper.determineGroup("kafka-broker"));
        assertEquals(StatusMapper.GROUP_INFRA, mapper.determineGroup("redis-cache"));
        assertEquals(StatusMapper.GROUP_APP, mapper.determineGroup("datashifter-pipeline-service"));
        assertEquals(StatusMapper.GROUP_APP, mapper.determineGroup("gateway-service"));
    }

    @Test
    void formatUptimeFormatsCorrectly() {
        Instant now = Instant.parse("2026-01-01T12:00:00Z");
        assertEquals("0s", mapper.formatUptime(now.minusSeconds(100), now, StatusMapper.STATUS_STOPPED));
        assertEquals("45s", mapper.formatUptime(now.minusSeconds(45), now, StatusMapper.STATUS_RUNNING));
        assertEquals("2m 5s", mapper.formatUptime(now.minusSeconds(125), now, StatusMapper.STATUS_RUNNING));
        assertEquals("1h 1m 5s", mapper.formatUptime(now.minusSeconds(3665), now, StatusMapper.STATUS_RUNNING));
    }
}
