package com.datashifter.pipeline.services.implementations;

import com.datashifter.common.events.KafkaTopics;
import com.datashifter.common.events.PipelineEvents.WorkflowStatusEvent;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.models.Workflow;
import com.datashifter.common.models.WorkflowNode;
import com.datashifter.pipeline.repositories.PipelineRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class WorkflowStatusPublisher {

    private final PipelineRepository pipelineRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public void publishWorkflowStatus(Workflow workflow, List<WorkflowNode> nodes) {
        Map<String, String> statuses = new HashMap<>();
        if (nodes != null && !nodes.isEmpty()) {
            List<String> ids = nodes.stream().map(WorkflowNode::getPipelineId).toList();
            Map<String, Pipeline> pipelineMap = pipelineRepository.findAllById(ids).stream()
                    .collect(Collectors.toMap(Pipeline::getId, p -> p, (a, b) -> a));
            for (WorkflowNode n : nodes) {
                Pipeline p = pipelineMap.get(n.getPipelineId());
                if (p != null && p.getStatus() != null) {
                    statuses.put(p.getId(), p.getStatus().name());
                }
            }
        }
        kafkaTemplate.send(KafkaTopics.WORKFLOW_STATUS,
                WorkflowStatusEvent.builder()
                        .workflowId(workflow.getId())
                        .orgId(workflow.getOrgId())
                        .status(workflow.getStatus())
                        .currentPipelineId(workflow.getCurrentPipelineId())
                        .pipelineStatuses(statuses)
                        .timestamp(Instant.now())
                        .build());
    }
}
