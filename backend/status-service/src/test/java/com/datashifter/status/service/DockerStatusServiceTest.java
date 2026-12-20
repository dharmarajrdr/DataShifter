package com.datashifter.status.service;

import com.datashifter.status.model.ServiceStatusDto;
import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.async.ResultCallback;
import com.github.dockerjava.api.command.InspectContainerCmd;
import com.github.dockerjava.api.command.InspectContainerResponse;
import com.github.dockerjava.api.command.ListContainersCmd;
import com.github.dockerjava.api.command.StatsCmd;
import com.github.dockerjava.api.model.Container;
import com.github.dockerjava.api.model.ContainerPort;
import com.github.dockerjava.api.model.CpuStatsConfig;
import com.github.dockerjava.api.model.CpuUsageConfig;
import com.github.dockerjava.api.command.HealthState;
import com.github.dockerjava.api.model.MemoryStatsConfig;
import com.github.dockerjava.api.model.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DockerStatusServiceTest {

    @Mock
    private DockerClient dockerClient;

    @Mock
    private ListContainersCmd listContainersCmd;

    private DockerStatusService dockerStatusService;

    @BeforeEach
    void setUp() {
        dockerStatusService = new DockerStatusService(dockerClient, new StatusMapper());
        when(dockerClient.listContainersCmd()).thenReturn(listContainersCmd);
        when(listContainersCmd.withShowAll(true)).thenReturn(listContainersCmd);
    }

    @Test
    void onStart_runningMoreThan30SecondsMapsToRunningWithStats() {
        Instant startedAt = Instant.now().minusSeconds(120);
        Container container = mockContainer("c1", "/datashifter-pipeline", "running", 8081, 8081);
        mockInspect("c1", "running", 0L, "healthy", startedAt);
        mockStats("c1", 200_000_000L, 100_000_000L, 2_000_000_000L, 1_000_000_000L, 2L, 104_857_600L);

        when(listContainersCmd.exec()).thenReturn(List.of(container));

        List<ServiceStatusDto> result = dockerStatusService.listServices();

        assertEquals(1, result.size());
        ServiceStatusDto dto = result.get(0);
        assertEquals("datashifter-pipeline", dto.name());
        assertEquals(8081, dto.port());
        assertEquals(StatusMapper.STATUS_RUNNING, dto.status());
        assertEquals(StatusMapper.GROUP_APP, dto.group());
        assertEquals(20.0, dto.cpuPercent());
        assertEquals(100.0, dto.memoryMb());
    }

    @Test
    void onStart_runningLessThan30SecondsMapsToStartedWithStats() {
        Instant startedAt = Instant.now().minusSeconds(10);
        Container container = mockContainer("c2", "/gateway-service", "running", 8080, 8080);
        mockInspect("c2", "running", 0L, null, startedAt);
        mockStats("c2", 150_000_000L, 100_000_000L, 2_000_000_000L, 1_000_000_000L, 1L, 52_428_800L);

        when(listContainersCmd.exec()).thenReturn(List.of(container));

        List<ServiceStatusDto> result = dockerStatusService.listServices();

        assertEquals(1, result.size());
        ServiceStatusDto dto = result.get(0);
        assertEquals("gateway-service", dto.name());
        assertEquals(StatusMapper.STATUS_STARTED, dto.status());
        assertEquals(5.0, dto.cpuPercent());
        assertEquals(50.0, dto.memoryMb());
    }

    @Test
    void onStop_exitedWithZeroExitCodeMapsToStoppedWithoutStats() {
        Instant startedAt = Instant.now().minusSeconds(300);
        Container container = mockContainer("c3", "/datashifter-postgres", "exited", null, 5432);
        mockInspect("c3", "exited", 0L, null, startedAt);

        when(listContainersCmd.exec()).thenReturn(List.of(container));

        List<ServiceStatusDto> result = dockerStatusService.listServices();

        assertEquals(1, result.size());
        ServiceStatusDto dto = result.get(0);
        assertEquals("datashifter-postgres", dto.name());
        assertEquals(5432, dto.port());
        assertEquals(StatusMapper.STATUS_STOPPED, dto.status());
        assertEquals("0s", dto.uptime());
        assertEquals(0.0, dto.cpuPercent());
        assertEquals(0.0, dto.memoryMb());
        assertEquals(StatusMapper.GROUP_INFRA, dto.group());
        verify(dockerClient, never()).statsCmd(anyString());
    }

    @Test
    void onCrash_exitedWithNonZeroExitCodeMapsToCrashedWithoutStats() {
        Instant startedAt = Instant.now().minusSeconds(45);
        Container container = mockContainer("c4", "/datashifter-worker", "exited", null, null);
        mockInspect("c4", "exited", 137L, null, startedAt);

        when(listContainersCmd.exec()).thenReturn(List.of(container));

        List<ServiceStatusDto> result = dockerStatusService.listServices();

        assertEquals(1, result.size());
        ServiceStatusDto dto = result.get(0);
        assertEquals("datashifter-worker", dto.name());
        assertNull(dto.port());
        assertEquals(StatusMapper.STATUS_CRASHED, dto.status());
        assertEquals("0s", dto.uptime());
        assertEquals(0.0, dto.cpuPercent());
        assertEquals(0.0, dto.memoryMb());
        verify(dockerClient, never()).statsCmd(anyString());
    }

    @Test
    void onStarting_createdRestartingAndHealthStartingMapToStarting() {
        Container created = mockContainer("c5", "/svc-created", "created", null, 8001);
        Container restarting = mockContainer("c6", "/svc-restarting", "restarting", null, 8002);
        Container healthStarting = mockContainer("c7", "/svc-health-starting", "running", 8003, 8003);

        mockInspect("c5", "created", 0L, null, null);
        mockInspect("c6", "restarting", 1L, null, null);
        mockInspect("c7", "running", 0L, "starting", Instant.now().minusSeconds(60));

        when(listContainersCmd.exec()).thenReturn(List.of(created, restarting, healthStarting));

        List<ServiceStatusDto> result = dockerStatusService.listServices();

        assertEquals(3, result.size());
        assertEquals(StatusMapper.STATUS_STARTING, result.get(0).status());
        assertEquals(StatusMapper.STATUS_STARTING, result.get(1).status());
        assertEquals(StatusMapper.STATUS_STARTING, result.get(2).status());
        verify(dockerClient, never()).statsCmd(anyString());
    }

    private Container mockContainer(String id, String name, String state, Integer publicPort, Integer privatePort) {
        Container container = mock(Container.class);
        when(container.getId()).thenReturn(id);
        when(container.getNames()).thenReturn(new String[]{name});
        when(container.getState()).thenReturn(state);

        if (publicPort != null || privatePort != null) {
            ContainerPort port = mock(ContainerPort.class);
            lenient().when(port.getPublicPort()).thenReturn(publicPort);
            lenient().when(port.getPrivatePort()).thenReturn(privatePort);
            when(container.getPorts()).thenReturn(new ContainerPort[]{port});
        } else {
            when(container.getPorts()).thenReturn(new ContainerPort[0]);
        }
        return container;
    }

    private void mockInspect(String containerId, String status, Long exitCode, String healthStatus, Instant startedAt) {
        InspectContainerCmd inspectCmd = mock(InspectContainerCmd.class);
        InspectContainerResponse response = mock(InspectContainerResponse.class);
        InspectContainerResponse.ContainerState containerState = mock(InspectContainerResponse.ContainerState.class);

        when(dockerClient.inspectContainerCmd(containerId)).thenReturn(inspectCmd);
        when(inspectCmd.exec()).thenReturn(response);
        when(response.getState()).thenReturn(containerState);
        when(containerState.getStatus()).thenReturn(status);
        when(containerState.getExitCodeLong()).thenReturn(exitCode);

        if (healthStatus != null) {
            HealthState health = mock(HealthState.class);
            when(health.getStatus()).thenReturn(healthStatus);
            when(containerState.getHealth()).thenReturn(health);
        }

        if (startedAt != null) {
            when(containerState.getStartedAt()).thenReturn(startedAt.toString());
        }
    }

    @SuppressWarnings("unchecked")
    private void mockStats(String containerId,
                           long totalUsage,
                           long preTotalUsage,
                           long systemUsage,
                           long preSystemUsage,
                           long onlineCpus,
                           long memoryUsageBytes) {
        StatsCmd statsCmd = mock(StatsCmd.class);
        when(dockerClient.statsCmd(containerId)).thenReturn(statsCmd);
        when(statsCmd.withNoStream(true)).thenReturn(statsCmd);

        Statistics stats = mock(Statistics.class);
        CpuStatsConfig cpuStats = mock(CpuStatsConfig.class);
        CpuStatsConfig preCpuStats = mock(CpuStatsConfig.class);
        CpuUsageConfig cpuUsage = mock(CpuUsageConfig.class);
        CpuUsageConfig preCpuUsage = mock(CpuUsageConfig.class);
        MemoryStatsConfig memoryStats = mock(MemoryStatsConfig.class);

        when(stats.getCpuStats()).thenReturn(cpuStats);
        when(stats.getPreCpuStats()).thenReturn(preCpuStats);
        when(cpuStats.getCpuUsage()).thenReturn(cpuUsage);
        when(preCpuStats.getCpuUsage()).thenReturn(preCpuUsage);
        when(cpuUsage.getTotalUsage()).thenReturn(totalUsage);
        when(preCpuUsage.getTotalUsage()).thenReturn(preTotalUsage);
        when(cpuStats.getSystemCpuUsage()).thenReturn(systemUsage);
        when(preCpuStats.getSystemCpuUsage()).thenReturn(preSystemUsage);
        when(cpuStats.getOnlineCpus()).thenReturn(onlineCpus);
        when(stats.getMemoryStats()).thenReturn(memoryStats);
        when(memoryStats.getUsage()).thenReturn(memoryUsageBytes);

        when(statsCmd.exec(any())).thenAnswer(invocation -> {
            ResultCallback<Statistics> callback = invocation.getArgument(0);
            callback.onNext(stats);
            callback.onComplete();
            return callback;
        });
    }
}
