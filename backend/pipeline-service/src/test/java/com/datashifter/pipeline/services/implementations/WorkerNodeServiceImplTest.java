package com.datashifter.pipeline.services.implementations;

import com.datashifter.pipeline.dtos.WorkerNodeDtos.*;
import com.datashifter.pipeline.models.DeploymentGroup;
import com.datashifter.pipeline.models.WorkerNode;
import com.datashifter.pipeline.models.WorkerNodeStatus;
import com.datashifter.pipeline.repositories.WorkerNodeRepository;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WorkerNodeServiceImplTest {

    @Mock
    private WorkerNodeRepository workerNodeRepository;

    private DeploymentMapper deploymentMapper;
    private WorkerNodeServiceImpl workerNodeService;

    @BeforeEach
    void setUp() {
        deploymentMapper = new DeploymentMapper();
        workerNodeService = spy(new WorkerNodeServiceImpl(workerNodeRepository, deploymentMapper));
    }

    @Test
    void registerNode_whenReachable_setsOnlineStatus() {
        RegisterWorkerNodeRequest request = RegisterWorkerNodeRequest.builder()
                .name("worker-1")
                .host("10.0.0.10")
                .port(8085)
                .authToken("secret")
                .build();

        when(workerNodeRepository.existsByName("worker-1")).thenReturn(false);
        doReturn(true).when(workerNodeService).isNodeReachable("10.0.0.10", 8085);
        when(workerNodeRepository.save(any(WorkerNode.class))).thenAnswer(inv -> {
            WorkerNode node = inv.getArgument(0);
            node.setId(UUID.randomUUID());
            return node;
        });

        WorkerNodeResponse response = workerNodeService.registerNode(request);

        assertNotNull(response.getId());
        assertEquals("worker-1", response.getName());
        assertEquals(WorkerNodeStatus.ONLINE, response.getStatus());
        assertNotNull(response.getLastHeartbeat());
    }

    @Test
    void registerNode_whenUnreachable_setsOfflineStatus() {
        RegisterWorkerNodeRequest request = RegisterWorkerNodeRequest.builder()
                .name("worker-2")
                .host("10.0.0.11")
                .port(8085)
                .build();

        when(workerNodeRepository.existsByName("worker-2")).thenReturn(false);
        doReturn(false).when(workerNodeService).isNodeReachable("10.0.0.11", 8085);
        when(workerNodeRepository.save(any(WorkerNode.class))).thenAnswer(inv -> {
            WorkerNode node = inv.getArgument(0);
            node.setId(UUID.randomUUID());
            return node;
        });

        WorkerNodeResponse response = workerNodeService.registerNode(request);

        assertEquals(WorkerNodeStatus.OFFLINE, response.getStatus());
        assertNull(response.getLastHeartbeat());
    }

    @Test
    void registerNode_whenDuplicateName_throwsIllegalArgumentException() {
        RegisterWorkerNodeRequest request = RegisterWorkerNodeRequest.builder()
                .name("worker-1")
                .host("10.0.0.10")
                .port(8085)
                .build();

        when(workerNodeRepository.existsByName("worker-1")).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> workerNodeService.registerNode(request));
        verify(workerNodeRepository, never()).save(any());
    }

    @Test
    void updateHeartbeat_updatesMetricsAndSetsOnline() {
        UUID nodeId = UUID.randomUUID();
        WorkerNode existing = WorkerNode.builder()
                .id(nodeId)
                .name("worker-1")
                .host("10.0.0.10")
                .port(8085)
                .status(WorkerNodeStatus.OFFLINE)
                .build();

        HeartbeatRequest heartbeat = HeartbeatRequest.builder()
                .cpuUsage(42.5)
                .freeMemoryMb(2048L)
                .totalMemoryMb(8192L)
                .activePipelines(3)
                .build();

        when(workerNodeRepository.findById(nodeId)).thenReturn(Optional.of(existing));
        when(workerNodeRepository.save(any(WorkerNode.class))).thenAnswer(inv -> inv.getArgument(0));

        WorkerNodeResponse response = workerNodeService.updateHeartbeat(nodeId, heartbeat);

        assertEquals(WorkerNodeStatus.ONLINE, response.getStatus());
        assertEquals(42.5, response.getCpuUsage());
        assertEquals(2048L, response.getFreeMemoryMb());
        assertEquals(8192L, response.getTotalMemoryMb());
        assertEquals(3, response.getActivePipelines());
        assertNotNull(response.getLastHeartbeat());
    }

    @Test
    void updateHeartbeat_whenNotFound_throwsEntityNotFoundException() {
        UUID nodeId = UUID.randomUUID();
        when(workerNodeRepository.findById(nodeId)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class,
                () -> workerNodeService.updateHeartbeat(nodeId, new HeartbeatRequest()));
    }

    @Test
    void deleteNode_detachesFromGroupsAndDeletes() {
        UUID nodeId = UUID.randomUUID();
        WorkerNode node = WorkerNode.builder()
                .id(nodeId)
                .name("worker-1")
                .host("10.0.0.10")
                .port(8085)
                .deploymentGroups(new HashSet<>())
                .build();
        DeploymentGroup group = DeploymentGroup.builder()
                .id(UUID.randomUUID())
                .name("EU-West")
                .nodes(new HashSet<>(Set.of(node)))
                .build();
        node.getDeploymentGroups().add(group);

        when(workerNodeRepository.findById(nodeId)).thenReturn(Optional.of(node));

        workerNodeService.deleteNode(nodeId);

        assertFalse(group.getNodes().contains(node));
        verify(workerNodeRepository).delete(node);
    }
}
