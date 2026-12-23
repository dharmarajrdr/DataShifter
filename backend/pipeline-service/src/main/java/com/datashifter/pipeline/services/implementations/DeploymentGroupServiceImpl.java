package com.datashifter.pipeline.services.implementations;

import com.datashifter.pipeline.dtos.DeploymentGroupDtos.*;
import com.datashifter.pipeline.models.CommunicationMode;
import com.datashifter.pipeline.models.DeploymentGroup;
import com.datashifter.pipeline.models.WorkerNode;
import com.datashifter.pipeline.repositories.DeploymentGroupRepository;
import com.datashifter.pipeline.repositories.WorkerNodeRepository;
import com.datashifter.pipeline.services.interfaces.DeploymentGroupService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeploymentGroupServiceImpl implements DeploymentGroupService {

    public static final String DEFAULT_GROUP_NAME = "Default";

    private final DeploymentGroupRepository deploymentGroupRepository;
    private final WorkerNodeRepository workerNodeRepository;
    private final DeploymentMapper deploymentMapper;

    @Autowired(required = false)
    private WorkerNodeServiceImpl workerNodeServiceImpl;

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void ensureDefaultGroup() {
        if (deploymentGroupRepository.findByIsDefaultTrue().isEmpty()
                && !deploymentGroupRepository.existsByName(DEFAULT_GROUP_NAME)) {
            DeploymentGroup defaultGroup = DeploymentGroup.builder()
                    .name(DEFAULT_GROUP_NAME)
                    .description("System default deployment group")
                    .isDefault(true)
                    .communicationMode(CommunicationMode.PULL)
                    .build();
            deploymentGroupRepository.save(defaultGroup);
            log.info("Seeded system Default deployment group");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<DeploymentGroupResponse> listGroups() {
        return deploymentGroupRepository.findAll().stream()
                .map(this::toEnrichedResponse)
                .toList();
    }

    private DeploymentGroupResponse toEnrichedResponse(DeploymentGroup group) {
        DeploymentGroupResponse response = deploymentMapper.toDeploymentGroupResponse(group);
        if (group.isDefault()) {
            response.setNodes(workerNodeRepository.findAll().stream()
                    .map(deploymentMapper::toWorkerNodeResponse)
                    .toList());
        }
        return enrichGroupNodes(response);
    }

    private DeploymentGroupResponse enrichGroupNodes(DeploymentGroupResponse group) {
        if (workerNodeServiceImpl != null && group.getNodes() != null) {
            group.setNodes(group.getNodes().stream()
                    .map(workerNodeServiceImpl::enrichFromRedisHeartbeat)
                    .toList());
        }
        return group;
    }

    @Override
    @Transactional(readOnly = true)
    public DeploymentGroupResponse getGroupById(UUID id) {
        DeploymentGroup group = deploymentGroupRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Deployment group not found: " + id));
        return toEnrichedResponse(group);
    }

    @Override
    @Transactional
    public DeploymentGroupResponse createGroup(CreateDeploymentGroupRequest request) {
        if (deploymentGroupRepository.existsByName(request.getName())) {
            throw new IllegalArgumentException("Deployment group with name '" + request.getName() + "' already exists");
        }

        Set<WorkerNode> nodes = resolveNodes(request.getNodeIds());

        DeploymentGroup group = DeploymentGroup.builder()
                .name(request.getName())
                .description(request.getDescription())
                .isDefault(false)
                .communicationMode(request.getCommunicationMode() != null
                        ? request.getCommunicationMode()
                        : CommunicationMode.PULL)
                .nodes(nodes)
                .build();

        DeploymentGroup saved = deploymentGroupRepository.save(group);
        log.info("Created deployment group '{}' with {} nodes", saved.getName(), saved.getNodes().size());
        return deploymentMapper.toDeploymentGroupResponse(saved);
    }

    @Override
    @Transactional
    public DeploymentGroupResponse updateGroup(UUID id, UpdateDeploymentGroupRequest request) {
        DeploymentGroup group = deploymentGroupRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Deployment group not found: " + id));

        if (request.getName() != null && !request.getName().isBlank() && !request.getName().equals(group.getName())) {
            if (group.isDefault()) {
                throw new IllegalArgumentException("Cannot rename the Default deployment group");
            }
            if (deploymentGroupRepository.existsByName(request.getName())) {
                throw new IllegalArgumentException("Deployment group with name '" + request.getName() + "' already exists");
            }
            group.setName(request.getName());
        }

        if (request.getDescription() != null) {
            group.setDescription(request.getDescription());
        }

        if (request.getCommunicationMode() != null) {
            group.setCommunicationMode(request.getCommunicationMode());
        }

        if (request.getNodeIds() != null) {
            group.setNodes(resolveNodes(request.getNodeIds()));
        }

        DeploymentGroup saved = deploymentGroupRepository.save(group);
        return deploymentMapper.toDeploymentGroupResponse(saved);
    }

    @Override
    @Transactional
    public DeploymentGroupResponse updateSettings(UUID id, UpdateDeploymentGroupSettingsRequest request) {
        DeploymentGroup group = deploymentGroupRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Deployment group not found: " + id));

        if (request.getSelectionStrategy() != null && !request.getSelectionStrategy().isBlank()) {
            group.setSelectionStrategy(request.getSelectionStrategy());
        }
        group.setMaxCpuPercent(request.getMaxCpuPercent());
        group.setMinFreeMemoryPercent(request.getMinFreeMemoryPercent());

        DeploymentGroup saved = deploymentGroupRepository.save(group);
        return toEnrichedResponse(saved);
    }

    @Override
    @Transactional
    public void deleteGroup(UUID id) {
        DeploymentGroup group = deploymentGroupRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Deployment group not found: " + id));

        if (group.isDefault()) {
            throw new IllegalStateException("Cannot delete the Default deployment group");
        }

        deploymentGroupRepository.delete(group);
        log.info("Deleted deployment group '{}' ({})", group.getName(), id);
    }

    private Set<WorkerNode> resolveNodes(Set<UUID> nodeIds) {
        if (nodeIds == null || nodeIds.isEmpty()) {
            return new HashSet<>();
        }
        return new HashSet<>(workerNodeRepository.findAllById(nodeIds));
    }
}
