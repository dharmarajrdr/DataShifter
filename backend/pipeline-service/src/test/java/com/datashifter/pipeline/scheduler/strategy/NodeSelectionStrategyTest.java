package com.datashifter.pipeline.scheduler.strategy;

import com.datashifter.pipeline.models.WorkerNode;
import com.datashifter.pipeline.models.WorkerNodeStatus;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class NodeSelectionStrategyTest {

    private final WorkerNode lowAppsNode = WorkerNode.builder()
            .id(UUID.randomUUID())
            .name("low-apps")
            .status(WorkerNodeStatus.ONLINE)
            .activePipelines(1)
            .cpuUsage(0.75)
            .freeMemoryMb(4000L)
            .totalMemoryMb(16000L)
            .build();

    private final WorkerNode lowCpuNode = WorkerNode.builder()
            .id(UUID.randomUUID())
            .name("low-cpu")
            .status(WorkerNodeStatus.ONLINE)
            .activePipelines(4)
            .cpuUsage(0.10)
            .freeMemoryMb(6000L)
            .totalMemoryMb(16000L)
            .build();

    private final WorkerNode highMemoryNode = WorkerNode.builder()
            .id(UUID.randomUUID())
            .name("high-mem")
            .status(WorkerNodeStatus.ONLINE)
            .activePipelines(3)
            .cpuUsage(0.50)
            .freeMemoryMb(14000L)
            .totalMemoryMb(16000L)
            .build();

    private final WorkerNode balancedBestNode = WorkerNode.builder()
            .id(UUID.randomUUID())
            .name("balanced-best")
            .status(WorkerNodeStatus.ONLINE)
            .activePipelines(1)
            .cpuUsage(0.15)
            .freeMemoryMb(13000L)
            .totalMemoryMb(16000L)
            .build();

    @Test
    void leastAppsStrategy_selectsNodeWithLowestActivePipelines() {
        NodeSelectionStrategy strategy = new LeastAppsStrategy();
        Optional<WorkerNode> selected = strategy.selectNode(List.of(lowCpuNode, highMemoryNode, lowAppsNode));

        assertThat(selected).isPresent();
        assertThat(selected.get().getName()).isEqualTo("low-apps");
    }

    @Test
    void leastCpuStrategy_selectsNodeWithLowestCpuUsage() {
        NodeSelectionStrategy strategy = new LeastCpuStrategy();
        Optional<WorkerNode> selected = strategy.selectNode(List.of(lowAppsNode, highMemoryNode, lowCpuNode));

        assertThat(selected).isPresent();
        assertThat(selected.get().getName()).isEqualTo("low-cpu");
    }

    @Test
    void leastMemoryStrategy_selectsNodeWithHighestFreeMemoryRatio() {
        NodeSelectionStrategy strategy = new LeastMemoryStrategy();
        Optional<WorkerNode> selected = strategy.selectNode(List.of(lowAppsNode, lowCpuNode, highMemoryNode));

        assertThat(selected).isPresent();
        assertThat(selected.get().getName()).isEqualTo("high-mem");
    }

    @Test
    void weightedLoadStrategy_selectsBestOverallNode() {
        NodeSelectionStrategy strategy = new WeightedLoadStrategy();
        Optional<WorkerNode> selected = strategy.selectNode(List.of(lowAppsNode, lowCpuNode, balancedBestNode));

        assertThat(selected).isPresent();
        assertThat(selected.get().getName()).isEqualTo("balanced-best");
    }

    @Test
    void strategies_returnEmptyForEmptyOrNullList() {
        List<NodeSelectionStrategy> strategies = List.of(
                new LeastAppsStrategy(),
                new LeastCpuStrategy(),
                new LeastMemoryStrategy(),
                new WeightedLoadStrategy()
        );
        for (NodeSelectionStrategy strategy : strategies) {
            assertThat(strategy.selectNode(List.of())).isEmpty();
            assertThat(strategy.selectNode(null)).isEmpty();
        }
    }

    @Test
    void factory_resolvesAllStrategiesAndDefaultsToWeightedLoad() {
        NodeSelectionStrategyFactory factory = new NodeSelectionStrategyFactory();

        assertThat(factory.getStrategy("LEAST_APPS")).isInstanceOf(LeastAppsStrategy.class);
        assertThat(factory.getStrategy("least_cpu")).isInstanceOf(LeastCpuStrategy.class);
        assertThat(factory.getStrategy("LEAST_MEMORY")).isInstanceOf(LeastMemoryStrategy.class);
        assertThat(factory.getStrategy("WEIGHTED_LOAD")).isInstanceOf(WeightedLoadStrategy.class);
        assertThat(factory.getStrategy(null)).isInstanceOf(WeightedLoadStrategy.class);
        assertThat(factory.getStrategy("UNKNOWN")).isInstanceOf(WeightedLoadStrategy.class);
    }
}
