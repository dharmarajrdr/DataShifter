package com.datashifter.pipeline.services.implementations;

import com.datashifter.pipeline.models.DeploymentGroup;
import com.datashifter.pipeline.models.WorkerNode;
import com.datashifter.pipeline.models.WorkerNodeStatus;
import com.datashifter.pipeline.repositories.DeploymentGroupRepository;
import com.datashifter.pipeline.repositories.WorkerNodeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NodeSchedulerServiceTest {

    @Mock
    private DeploymentGroupRepository deploymentGroupRepository;

    @Mock
    private WorkerNodeRepository workerNodeRepository;

    @InjectMocks
    private NodeSchedulerServiceImpl nodeSchedulerService;

    @Test
    void selectBestNode_picksHighestFreeMemoryAndLowestCpuAmongOnlineNodes() {
        UUID groupId = UUID.randomUUID();

        WorkerNode offlineNode = WorkerNode.builder()
                .id(UUID.randomUUID())
                .name("offline-node")
                .status(WorkerNodeStatus.OFFLINE)
                .freeMemoryMb(16000L)
                .totalMemoryMb(16000L)
                .cpuUsage(0.05)
                .activePipelines(0)
                .build();

        WorkerNode busyOnlineNode = WorkerNode.builder()
                .id(UUID.randomUUID())
                .name("busy-online-node")
                .status(WorkerNodeStatus.ONLINE)
                .freeMemoryMb(4000L)
                .totalMemoryMb(16000L)
                .cpuUsage(0.80)
                .activePipelines(5)
                .build();

        WorkerNode bestOnlineNode = WorkerNode.builder()
                .id(UUID.randomUUID())
                .name("best-online-node")
                .status(WorkerNodeStatus.ONLINE)
                .freeMemoryMb(12000L)
                .totalMemoryMb(16000L)
                .cpuUsage(0.15)
                .activePipelines(1)
                .build();

        DeploymentGroup group = DeploymentGroup.builder()
                .id(groupId)
                .name("Prod-Group")
                .isDefault(false)
                .nodes(Set.of(offlineNode, busyOnlineNode, bestOnlineNode))
                .build();

        when(deploymentGroupRepository.findById(groupId)).thenReturn(Optional.of(group));

        Optional<WorkerNode> selected = nodeSchedulerService.selectBestNode(groupId);

        assertThat(selected).isPresent();
        assertThat(selected.get().getName()).isEqualTo("best-online-node");
    }

    @Test
    void selectBestNode_returnsEmptyWhenAllNodesOffline() {
        UUID groupId = UUID.randomUUID();

        WorkerNode offlineNode1 = WorkerNode.builder()
                .id(UUID.randomUUID())
                .name("offline-1")
                .status(WorkerNodeStatus.OFFLINE)
                .freeMemoryMb(8000L)
                .totalMemoryMb(16000L)
                .cpuUsage(0.10)
                .build();

        WorkerNode offlineNode2 = WorkerNode.builder()
                .id(UUID.randomUUID())
                .name("offline-2")
                .status(WorkerNodeStatus.OFFLINE)
                .freeMemoryMb(12000L)
                .totalMemoryMb(16000L)
                .cpuUsage(0.05)
                .build();

        DeploymentGroup group = DeploymentGroup.builder()
                .id(groupId)
                .name("Offline-Group")
                .isDefault(false)
                .nodes(Set.of(offlineNode1, offlineNode2))
                .build();

        when(deploymentGroupRepository.findById(groupId)).thenReturn(Optional.of(group));

        Optional<WorkerNode> selected = nodeSchedulerService.selectBestNode(groupId);

        assertThat(selected).isEmpty();
    }

    @Test
    void selectBestNode_defaultGroupWithNoExplicitNodes_fallsBackToAllOnlineNodes() {
        UUID defaultGroupId = UUID.randomUUID();

        DeploymentGroup defaultGroup = DeploymentGroup.builder()
                .id(defaultGroupId)
                .name("Default")
                .isDefault(true)
                .nodes(Set.of())
                .build();

        WorkerNode onlineNode = WorkerNode.builder()
                .id(UUID.randomUUID())
                .name("fallback-online")
                .status(WorkerNodeStatus.ONLINE)
                .freeMemoryMb(8000L)
                .totalMemoryMb(16000L)
                .cpuUsage(0.20)
                .activePipelines(0)
                .build();

        when(deploymentGroupRepository.findById(defaultGroupId)).thenReturn(Optional.of(defaultGroup));
        when(workerNodeRepository.findAll()).thenReturn(List.of(onlineNode));

        Optional<WorkerNode> selected = nodeSchedulerService.selectBestNode(defaultGroupId);

        assertThat(selected).isPresent();
        assertThat(selected.get().getName()).isEqualTo("fallback-online");
    }

    @Test
    void selectBestNode_excludesNodesExceedingMaxCpuPercent() {
        UUID groupId = UUID.randomUUID();

        WorkerNode highCpuNode = WorkerNode.builder()
                .id(UUID.randomUUID())
                .name("high-cpu-node")
                .status(WorkerNodeStatus.ONLINE)
                .freeMemoryMb(14000L)
                .totalMemoryMb(16000L)
                .cpuUsage(85.0)
                .activePipelines(0)
                .build();

        WorkerNode eligibleNode = WorkerNode.builder()
                .id(UUID.randomUUID())
                .name("eligible-node")
                .status(WorkerNodeStatus.ONLINE)
                .freeMemoryMb(8000L)
                .totalMemoryMb(16000L)
                .cpuUsage(60.0)
                .activePipelines(1)
                .build();

        DeploymentGroup group = DeploymentGroup.builder()
                .id(groupId)
                .name("CPU-Capped-Group")
                .isDefault(false)
                .maxCpuPercent(75.0)
                .nodes(Set.of(highCpuNode, eligibleNode))
                .build();

        when(deploymentGroupRepository.findById(groupId)).thenReturn(Optional.of(group));

        Optional<WorkerNode> selected = nodeSchedulerService.selectBestNode(groupId);

        assertThat(selected).isPresent();
        assertThat(selected.get().getName()).isEqualTo("eligible-node");
    }

    @Test
    void selectBestNode_excludesNodesBelowMinFreeMemoryPercent() {
        UUID groupId = UUID.randomUUID();

        // 10% free memory (1600 / 16000) -> below 25% threshold
        WorkerNode lowMemoryNode = WorkerNode.builder()
                .id(UUID.randomUUID())
                .name("low-mem-node")
                .status(WorkerNodeStatus.ONLINE)
                .freeMemoryMb(1600L)
                .totalMemoryMb(16000L)
                .cpuUsage(10.0)
                .activePipelines(0)
                .build();

        // 50% free memory (8000 / 16000) -> meets 25% threshold
        WorkerNode eligibleNode = WorkerNode.builder()
                .id(UUID.randomUUID())
                .name("eligible-mem-node")
                .status(WorkerNodeStatus.ONLINE)
                .freeMemoryMb(8000L)
                .totalMemoryMb(16000L)
                .cpuUsage(40.0)
                .activePipelines(2)
                .build();

        DeploymentGroup group = DeploymentGroup.builder()
                .id(groupId)
                .name("Mem-Floor-Group")
                .isDefault(false)
                .minFreeMemoryPercent(25.0)
                .nodes(Set.of(lowMemoryNode, eligibleNode))
                .build();

        when(deploymentGroupRepository.findById(groupId)).thenReturn(Optional.of(group));

        Optional<WorkerNode> selected = nodeSchedulerService.selectBestNode(groupId);

        assertThat(selected).isPresent();
        assertThat(selected.get().getName()).isEqualTo("eligible-mem-node");
    }
}
