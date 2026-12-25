package com.datashifter.pipeline.services.implementations;

import com.datashifter.pipeline.dtos.DeploymentGroupDtos.*;
import com.datashifter.pipeline.models.CommunicationMode;
import com.datashifter.pipeline.models.DeploymentGroup;
import com.datashifter.pipeline.models.WorkerNode;
import com.datashifter.pipeline.models.WorkerNodeStatus;
import com.datashifter.pipeline.repositories.DeploymentGroupRepository;
import com.datashifter.pipeline.repositories.WorkerNodeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DeploymentGroupServiceImplTest {

    @Mock
    private DeploymentGroupRepository deploymentGroupRepository;

    @Mock
    private WorkerNodeRepository workerNodeRepository;

    private DeploymentMapper deploymentMapper;
    private DeploymentGroupServiceImpl deploymentGroupService;

    @BeforeEach
    void setUp() {
        deploymentMapper = new DeploymentMapper();
        deploymentGroupService = new DeploymentGroupServiceImpl(
                deploymentGroupRepository, workerNodeRepository, deploymentMapper);
    }

    @Test
    void ensureDefaultGroup_seedsDefaultWhenMissing() {
        when(deploymentGroupRepository.findByIsDefaultTrue()).thenReturn(Optional.empty());
        when(deploymentGroupRepository.existsByName("Default")).thenReturn(false);

        deploymentGroupService.ensureDefaultGroup();

        ArgumentCaptor<DeploymentGroup> captor = ArgumentCaptor.forClass(DeploymentGroup.class);
        verify(deploymentGroupRepository).save(captor.capture());
        DeploymentGroup saved = captor.getValue();
        assertEquals("Default", saved.getName());
        assertTrue(saved.isDefault());
        assertEquals(CommunicationMode.PULL, saved.getCommunicationMode());
    }

    @Test
    void ensureDefaultGroup_skipsWhenAlreadyExists() {
        when(deploymentGroupRepository.findByIsDefaultTrue())
                .thenReturn(Optional.of(DeploymentGroup.builder().name("Default").isDefault(true).build()));

        deploymentGroupService.ensureDefaultGroup();

        verify(deploymentGroupRepository, never()).save(any());
    }

    @Test
    void createGroup_assignsManyToManyNodes() {
        UUID node1Id = UUID.randomUUID();
        UUID node2Id = UUID.randomUUID();
        WorkerNode node1 = WorkerNode.builder().id(node1Id).name("node-a").host("10.0.0.1").port(8085).status(WorkerNodeStatus.ONLINE).build();
        WorkerNode node2 = WorkerNode.builder().id(node2Id).name("node-b").host("10.0.0.2").port(8085).status(WorkerNodeStatus.ONLINE).build();

        CreateDeploymentGroupRequest request = CreateDeploymentGroupRequest.builder()
                .name("US-East")
                .description("US East workers")
                .communicationMode(CommunicationMode.PUSH)
                .nodeIds(Set.of(node1Id, node2Id))
                .build();

        when(deploymentGroupRepository.existsByName("US-East")).thenReturn(false);
        when(workerNodeRepository.findAllById(request.getNodeIds())).thenReturn(List.of(node1, node2));
        when(deploymentGroupRepository.save(any(DeploymentGroup.class))).thenAnswer(inv -> {
            DeploymentGroup g = inv.getArgument(0);
            g.setId(UUID.randomUUID());
            return g;
        });

        DeploymentGroupResponse response = deploymentGroupService.createGroup(request);

        assertNotNull(response.getId());
        assertEquals("US-East", response.getName());
        assertFalse(response.isDefault());
        assertEquals(CommunicationMode.PUSH, response.getCommunicationMode());
        assertEquals(2, response.getNodes().size());
    }

    @Test
    void createGroup_whenDuplicateName_throwsIllegalArgumentException() {
        CreateDeploymentGroupRequest request = CreateDeploymentGroupRequest.builder()
                .name("US-East")
                .build();

        when(deploymentGroupRepository.existsByName("US-East")).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> deploymentGroupService.createGroup(request));
        verify(deploymentGroupRepository, never()).save(any());
    }

    @Test
    void updateGroup_updatesFieldsAndNodes() {
        UUID groupId = UUID.randomUUID();
        UUID nodeId = UUID.randomUUID();
        WorkerNode node = WorkerNode.builder().id(nodeId).name("node-c").host("10.0.0.3").port(8085).status(WorkerNodeStatus.ONLINE).build();

        DeploymentGroup existing = DeploymentGroup.builder()
                .id(groupId)
                .name("Old-Name")
                .description("Old desc")
                .isDefault(false)
                .communicationMode(CommunicationMode.PULL)
                .nodes(new HashSet<>())
                .build();

        UpdateDeploymentGroupRequest request = UpdateDeploymentGroupRequest.builder()
                .name("New-Name")
                .description("New desc")
                .communicationMode(CommunicationMode.PUSH)
                .nodeIds(Set.of(nodeId))
                .build();

        when(deploymentGroupRepository.findById(groupId)).thenReturn(Optional.of(existing));
        when(deploymentGroupRepository.existsByName("New-Name")).thenReturn(false);
        when(workerNodeRepository.findAllById(Set.of(nodeId))).thenReturn(List.of(node));
        when(deploymentGroupRepository.save(any(DeploymentGroup.class))).thenAnswer(inv -> inv.getArgument(0));

        DeploymentGroupResponse response = deploymentGroupService.updateGroup(groupId, request);

        assertEquals("New-Name", response.getName());
        assertEquals("New desc", response.getDescription());
        assertEquals(CommunicationMode.PUSH, response.getCommunicationMode());
        assertEquals(1, response.getNodes().size());
    }

    @Test
    void deleteGroup_whenDefaultGroup_throwsIllegalStateException() {
        UUID defaultId = UUID.randomUUID();
        DeploymentGroup defaultGroup = DeploymentGroup.builder()
                .id(defaultId)
                .name("Default")
                .isDefault(true)
                .build();

        when(deploymentGroupRepository.findById(defaultId)).thenReturn(Optional.of(defaultGroup));

        assertThrows(IllegalStateException.class, () -> deploymentGroupService.deleteGroup(defaultId));
        verify(deploymentGroupRepository, never()).delete(any());
    }

    @Test
    void deleteGroup_whenCustomGroup_deletesSuccessfully() {
        UUID groupId = UUID.randomUUID();
        DeploymentGroup customGroup = DeploymentGroup.builder()
                .id(groupId)
                .name("Custom")
                .isDefault(false)
                .build();

        when(deploymentGroupRepository.findById(groupId)).thenReturn(Optional.of(customGroup));

        deploymentGroupService.deleteGroup(groupId);

        verify(deploymentGroupRepository).delete(customGroup);
    }

    @Test
    void listGroups_populatesDefaultGroupWithAllWorkerNodes() {
        UUID defaultId = UUID.randomUUID();
        DeploymentGroup defaultGroup = DeploymentGroup.builder()
                .id(defaultId)
                .name("Default")
                .isDefault(true)
                .build();

        WorkerNode node1 = WorkerNode.builder().id(UUID.randomUUID()).name("worker-1").host("10.0.0.1").port(8085).status(WorkerNodeStatus.ONLINE).build();
        WorkerNode node2 = WorkerNode.builder().id(UUID.randomUUID()).name("worker-2").host("10.0.0.2").port(8085).status(WorkerNodeStatus.OFFLINE).build();

        when(deploymentGroupRepository.findAll()).thenReturn(List.of(defaultGroup));
        when(workerNodeRepository.findAll()).thenReturn(List.of(node1, node2));

        List<DeploymentGroupResponse> groups = deploymentGroupService.listGroups();

        assertEquals(1, groups.size());
        assertEquals(2, groups.get(0).getNodes().size());
    }

    @Test
    void getGroupById_populatesDefaultGroupWithAllWorkerNodes() {
        UUID defaultId = UUID.randomUUID();
        DeploymentGroup defaultGroup = DeploymentGroup.builder()
                .id(defaultId)
                .name("Default")
                .isDefault(true)
                .build();

        WorkerNode node1 = WorkerNode.builder().id(UUID.randomUUID()).name("worker-1").host("10.0.0.1").port(8085).status(WorkerNodeStatus.ONLINE).build();

        when(deploymentGroupRepository.findById(defaultId)).thenReturn(Optional.of(defaultGroup));
        when(workerNodeRepository.findAll()).thenReturn(List.of(node1));

        DeploymentGroupResponse response = deploymentGroupService.getGroupById(defaultId);

        assertEquals(1, response.getNodes().size());
        assertEquals("worker-1", response.getNodes().get(0).getName());
    }

    @Test
    void updateSettings_allowsUpdatingDefaultGroupSettings() {
        UUID defaultId = UUID.randomUUID();
        DeploymentGroup defaultGroup = DeploymentGroup.builder()
                .id(defaultId)
                .name("Default")
                .isDefault(true)
                .selectionStrategy("WEIGHTED_LOAD")
                .build();

        UpdateDeploymentGroupSettingsRequest request = UpdateDeploymentGroupSettingsRequest.builder()
                .selectionStrategy("ROUND_ROBIN")
                .maxCpuPercent(80.0)
                .minFreeMemoryPercent(20.0)
                .build();

        when(deploymentGroupRepository.findById(defaultId)).thenReturn(Optional.of(defaultGroup));
        when(deploymentGroupRepository.save(any(DeploymentGroup.class))).thenAnswer(inv -> inv.getArgument(0));
        when(workerNodeRepository.findAll()).thenReturn(List.of());

        DeploymentGroupResponse response = deploymentGroupService.updateSettings(defaultId, request);

        assertEquals("ROUND_ROBIN", response.getSelectionStrategy());
        assertEquals(80.0, response.getMaxCpuPercent());
        assertEquals(20.0, response.getMinFreeMemoryPercent());
        verify(deploymentGroupRepository).save(defaultGroup);
    }
}
