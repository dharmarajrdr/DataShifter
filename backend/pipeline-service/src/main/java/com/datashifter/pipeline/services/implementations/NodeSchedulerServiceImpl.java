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
        return selectBestNode(deploymentGroupId, NodeSelectionStrategyFactory.WEIGHTED_LOAD);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<WorkerNode> selectBestNode(UUID deploymentGroupId, String strategy) {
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

        List<WorkerNode> onlineNodes = candidates.stream()
                .filter(node -> node.getStatus() == WorkerNodeStatus.ONLINE)
                .toList();

        NodeSelectionStrategyFactory factory = strategyFactory != null
                ? strategyFactory
                : new NodeSelectionStrategyFactory();
        NodeSelectionStrategy selectionStrategy = factory.getStrategy(strategy);
        return selectionStrategy.selectNode(onlineNodes);
    }
}
