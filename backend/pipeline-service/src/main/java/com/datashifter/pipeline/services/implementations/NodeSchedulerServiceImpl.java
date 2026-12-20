package com.datashifter.pipeline.services.implementations;

import com.datashifter.pipeline.models.DeploymentGroup;
import com.datashifter.pipeline.models.WorkerNode;
import com.datashifter.pipeline.models.WorkerNodeStatus;
import com.datashifter.pipeline.repositories.DeploymentGroupRepository;
import com.datashifter.pipeline.repositories.WorkerNodeRepository;
import com.datashifter.pipeline.services.interfaces.NodeSchedulerService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NodeSchedulerServiceImpl implements NodeSchedulerService {

    private final DeploymentGroupRepository deploymentGroupRepository;
    private final WorkerNodeRepository workerNodeRepository;

    @Override
    @Transactional(readOnly = true)
    public Optional<WorkerNode> selectBestNode(UUID deploymentGroupId) {
        Collection<WorkerNode> candidates;

        if (deploymentGroupId == null) {
            candidates = workerNodeRepository.findAll();
        } else {
            Optional<DeploymentGroup> groupOpt = deploymentGroupRepository.findById(deploymentGroupId);
            if (groupOpt.isEmpty()) {
                return Optional.empty();
            }
            DeploymentGroup group = groupOpt.get();
            if (group.isDefault() && (group.getNodes() == null || group.getNodes().isEmpty())) {
                candidates = workerNodeRepository.findAll();
            } else {
                candidates = group.getNodes();
            }
        }

        if (candidates == null || candidates.isEmpty()) {
            return Optional.empty();
        }

        return candidates.stream()
                .filter(node -> node.getStatus() == WorkerNodeStatus.ONLINE)
                .max(Comparator
                        .comparingDouble(this::computeScore)
                        .thenComparing(Comparator.comparingInt(this::getActivePipelines).reversed()));
    }

    private double computeScore(WorkerNode node) {
        double freeMemoryRatio = 0.0;
        if (node.getTotalMemoryMb() != null && node.getTotalMemoryMb() > 0 && node.getFreeMemoryMb() != null) {
            freeMemoryRatio = Math.min(1.0, Math.max(0.0, (double) node.getFreeMemoryMb() / node.getTotalMemoryMb()));
        }

        double cpuRatio = 0.0;
        if (node.getCpuUsage() != null) {
            double rawCpu = node.getCpuUsage() > 1.0 ? node.getCpuUsage() / 100.0 : node.getCpuUsage();
            cpuRatio = Math.min(1.0, Math.max(0.0, rawCpu));
        }

        return freeMemoryRatio * 0.6 + (1.0 - cpuRatio) * 0.4;
    }

    private int getActivePipelines(WorkerNode node) {
        return node.getActivePipelines() != null ? node.getActivePipelines() : 0;
    }
}
