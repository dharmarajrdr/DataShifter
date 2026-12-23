package com.datashifter.pipeline.services.implementations;

import com.datashifter.pipeline.models.DeploymentGroup;
import com.datashifter.pipeline.models.WorkerNode;
import com.datashifter.pipeline.models.WorkerNodeStatus;
import com.datashifter.pipeline.repositories.DeploymentGroupRepository;
import com.datashifter.pipeline.repositories.WorkerNodeRepository;
import com.datashifter.pipeline.scheduler.strategy.NodeSelectionStrategy;
import com.datashifter.pipeline.scheduler.strategy.NodeSelectionStrategyFactory;
import com.datashifter.pipeline.services.interfaces.NodeSchedulerService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NodeSchedulerServiceImpl implements NodeSchedulerService {

    private final DeploymentGroupRepository deploymentGroupRepository;
    private final WorkerNodeRepository workerNodeRepository;

    @Autowired(required = false)
    private NodeSelectionStrategyFactory strategyFactory;

    @Override
    @Transactional(readOnly = true)
    public Optional<WorkerNode> selectBestNode(UUID deploymentGroupId) {
        return selectBestNode(deploymentGroupId, null);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<WorkerNode> selectBestNode(UUID deploymentGroupId, String strategy) {
        Collection<WorkerNode> candidates;
        DeploymentGroup group = null;

        if (deploymentGroupId == null) {
            candidates = workerNodeRepository.findAll();
        } else {
            Optional<DeploymentGroup> groupOpt = deploymentGroupRepository.findById(deploymentGroupId);
            if (groupOpt.isEmpty()) {
                return Optional.empty();
            }
            group = groupOpt.get();
            if (group.isDefault() && (group.getNodes() == null || group.getNodes().isEmpty())) {
                candidates = workerNodeRepository.findAll();
            } else {
                candidates = group.getNodes();
            }
        }

        if (candidates == null || candidates.isEmpty()) {
            return Optional.empty();
        }

        final Double maxCpuPercent = group != null ? group.getMaxCpuPercent() : null;
        final Double minFreeMemoryPercent = group != null ? group.getMinFreeMemoryPercent() : null;

        List<WorkerNode> eligibleNodes = candidates.stream()
                .filter(node -> node.getStatus() == WorkerNodeStatus.ONLINE)
                .filter(node -> isWithinCpuThreshold(node, maxCpuPercent))
                .filter(node -> isWithinMemoryThreshold(node, minFreeMemoryPercent))
                .toList();

        String effectiveStrategy = (strategy != null && !strategy.isBlank())
                ? strategy
                : (group != null && group.getSelectionStrategy() != null
                        ? group.getSelectionStrategy()
                        : NodeSelectionStrategyFactory.WEIGHTED_LOAD);

        NodeSelectionStrategyFactory factory = strategyFactory != null
                ? strategyFactory
                : new NodeSelectionStrategyFactory();
        NodeSelectionStrategy selectionStrategy = factory.getStrategy(effectiveStrategy);
        return selectionStrategy.selectNode(eligibleNodes);
    }

    private boolean isWithinCpuThreshold(WorkerNode node, Double maxCpuPercent) {
        if (maxCpuPercent == null) {
            return true;
        }
        if (node.getCpuUsage() == null) {
            return true;
        }
        return node.getCpuUsage() <= maxCpuPercent;
    }

    private boolean isWithinMemoryThreshold(WorkerNode node, Double minFreeMemoryPercent) {
        if (minFreeMemoryPercent == null) {
            return true;
        }
        if (node.getTotalMemoryMb() == null || node.getTotalMemoryMb() <= 0 || node.getFreeMemoryMb() == null) {
            return false;
        }
        double freeMemoryPercent = (node.getFreeMemoryMb() * 100.0) / node.getTotalMemoryMb();
        return freeMemoryPercent >= minFreeMemoryPercent;
    }
}
