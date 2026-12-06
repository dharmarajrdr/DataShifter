package com.datashifter.pipeline.services.implementations;

import com.datashifter.common.dtos.WorkflowDtos.WorkflowResponse;
import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.events.KafkaTopics;
import com.datashifter.common.events.PipelineEvents.StatusChangeEvent;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.models.Workflow;
import com.datashifter.common.models.WorkflowNode;
import com.datashifter.common.repositories.CommonWorkflowNodeRepository;
import com.datashifter.common.repositories.CommonWorkflowRepository;
import com.datashifter.pipeline.repositories.PipelineRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class WorkflowValidationHelper {

    private final CommonWorkflowRepository workflowRepository;
    private final CommonWorkflowNodeRepository nodeRepository;
    private final PipelineRepository pipelineRepository;
    private final MappingService mappingService;
    private final ObjectMapper objectMapper;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final WorkflowCanvasHelper canvasHelper;
    private final WorkflowStatusPublisher statusPublisher;
    private final WorkflowMapper workflowMapper;

    public WorkflowResponse validatePipelines(Workflow workflow) {
        List<WorkflowNode> nodes = nodeRepository.findByWorkflow_Id(workflow.getId());
        if (nodes.isEmpty()) {
            return workflowMapper.toFullResponse(workflow);
        }

        List<String> pipelineIds = nodes.stream().map(WorkflowNode::getPipelineId).toList();
        for (Pipeline pipeline : pipelineRepository.findAllById(pipelineIds)) {
            if (pipeline.getStatus() == PipelineStatus.NOT_VALIDATED
                    || pipeline.getStatus() == PipelineStatus.DRAFT
                    || pipeline.getStatus() == PipelineStatus.INVALID) {
                PipelineStatus prevStatus = pipeline.getStatus();
                List<String> valErrors = mappingService.validatePipeline(pipeline);
                if (valErrors.isEmpty()) {
                    pipeline.setStatus(PipelineStatus.VALIDATED);
                    pipeline.setValidationErrors(null);
                } else {
                    pipeline.setStatus(PipelineStatus.INVALID);
                    try {
                        pipeline.setValidationErrors(objectMapper.writeValueAsString(valErrors));
                    } catch (Exception ex) {
                        pipeline.setValidationErrors(String.join("\n", valErrors));
                    }
                }
                pipelineRepository.save(pipeline);
                try {
                    kafkaTemplate.send(KafkaTopics.PIPELINE_STATUS,
                            StatusChangeEvent.builder()
                                    .pipelineId(pipeline.getId())
                                    .previousStatus(prevStatus)
                                    .newStatus(pipeline.getStatus())
                                    .timestamp(Instant.now())
                                    .build());
                } catch (Exception e) {
                    log.warn("Failed to publish pipeline status event for {}: {}", pipeline.getId(), e.getMessage());
                }
            }
        }

        pipelineRepository.flush();
        canvasHelper.refreshDerivedStatus(workflow);
        workflow = workflowRepository.save(workflow);
        statusPublisher.publishWorkflowStatus(workflow, nodes);

        log.info("Validated pipelines for workflow '{}' ({})", workflow.getName(), workflow.getId());
        return workflowMapper.toFullResponse(workflow);
    }
}
