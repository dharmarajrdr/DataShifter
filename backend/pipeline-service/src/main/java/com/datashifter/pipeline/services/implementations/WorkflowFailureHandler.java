package com.datashifter.pipeline.services.implementations;

import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.enums.WorkflowFailureAction;
import com.datashifter.common.enums.WorkflowStatus;
import com.datashifter.common.events.KafkaTopics;
import com.datashifter.common.events.PipelineEvents.PipelineCommandEvent;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.models.Workflow;
import com.datashifter.common.models.WorkflowEdge;
import com.datashifter.common.models.WorkflowNode;
import com.datashifter.common.repositories.CommonWorkflowEdgeRepository;
import com.datashifter.common.repositories.CommonWorkflowRepository;
import com.datashifter.pipeline.repositories.PipelineRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class WorkflowFailureHandler {

    private final CommonWorkflowRepository workflowRepository;
    private final CommonWorkflowEdgeRepository edgeRepository;
    private final PipelineRepository pipelineRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final WorkflowCanvasHelper canvasHelper;
    private final WorkflowStatusPublisher statusPublisher;

    public void handleErroredPipeline(
            Workflow workflow,
            String pipelineId,
            List<WorkflowNode> allNodes,
            List<WorkflowEdge> allEdges,
            List<WorkflowEdge> outgoingEdges,
            Map<String, Pipeline> pipelineMap,
            WorkflowExecutionHelper executionHelper) {
        if (outgoingEdges.isEmpty()) {
            executionHelper.finalizeOrUpdateWorkflowExecutionState(workflow, allNodes, pipelineMap);
            log.warn("Workflow '{}': leaf pipeline '{}' failed.", workflow.getName(), pipelineId);
            return;
        }

        boolean shouldStopWorkflow = outgoingEdges.stream()
                .map(executionHelper::effectiveFailureAction)
                .anyMatch(a -> a == WorkflowFailureAction.STOP_WORKFLOW);

        if (shouldStopWorkflow) {
            log.warn("Workflow '{}': pipeline '{}' failed and edge action is STOP_WORKFLOW. Stopping all running pipelines.",
                    workflow.getName(), pipelineId);
            stopAllOtherRunningPipelines(pipelineId, allNodes, pipelineMap, executionHelper);
            workflow.setStatus(WorkflowStatus.FAILED);
            workflow.setCurrentPipelineId(null);
            workflowRepository.save(workflow);
            statusPublisher.publishWorkflowStatus(workflow, allNodes);
            return;
        }

        for (WorkflowEdge edge : outgoingEdges) {
            WorkflowFailureAction action = executionHelper.effectiveFailureAction(edge);
            String targetPipelineId = edge.getTargetPipelineId();

            if (action == WorkflowFailureAction.CONTINUE_PIPELINE) {
                if (executionHelper.canTriggerSuccessor(targetPipelineId, allEdges, pipelineMap)) {
                    log.warn("Workflow '{}': pipeline '{}' failed, but edge action is CONTINUE_PIPELINE. Starting '{}'.",
                            workflow.getName(), pipelineId, targetPipelineId);
                    executionHelper.triggerSuccessorPipeline(workflow, allNodes, targetPipelineId, pipelineMap, null);
                }
            } else if (action == WorkflowFailureAction.STOP_PIPELINE) {
                log.warn("Workflow '{}': pipeline '{}' failed and edge action is STOP_PIPELINE for '{}'.",
                        workflow.getName(), pipelineId, targetPipelineId);
                Pipeline targetPipeline = executionHelper.resolvePipeline(targetPipelineId, pipelineMap);
                if (targetPipeline != null) {
                    targetPipeline.setStatus(PipelineStatus.ERRORED);
                    pipelineRepository.save(targetPipeline);
                    pipelineMap.put(targetPipelineId, targetPipeline);
                }

                List<WorkflowEdge> nextEdges = edgeRepository.findByWorkflow_IdAndSourcePipelineId(
                        workflow.getId(), targetPipelineId);
                allEdges = canvasHelper.mergeEdges(allEdges, nextEdges);
                for (WorkflowEdge nextEdge : nextEdges) {
                    String downstreamPipelineId = nextEdge.getTargetPipelineId();
                    if (executionHelper.canTriggerSuccessorAfterStoppedNode(downstreamPipelineId, targetPipelineId, allEdges, pipelineMap)) {
                        log.info("Workflow '{}': skipping stopped pipeline '{}' and advancing to downstream pipeline '{}'.",
                                workflow.getName(), targetPipelineId, downstreamPipelineId);
                        executionHelper.triggerSuccessorPipeline(workflow, allNodes, downstreamPipelineId, pipelineMap, null);
                    }
                }
            }
        }
        executionHelper.finalizeOrUpdateWorkflowExecutionState(workflow, allNodes, pipelineMap);
    }

    private void stopAllOtherRunningPipelines(
            String failedPipelineId, List<WorkflowNode> allNodes, Map<String, Pipeline> pipelineMap, WorkflowExecutionHelper executionHelper) {
        for (WorkflowNode node : allNodes) {
            String pid = node.getPipelineId();
            if (pid.equals(failedPipelineId)) continue;
            Pipeline p = executionHelper.resolvePipeline(pid, pipelineMap);
            if (p != null && (p.getStatus() == PipelineStatus.RUNNING || p.getStatus() == PipelineStatus.PAUSED)) {
                p.setStatus(PipelineStatus.ERRORED);
                pipelineRepository.save(p);
                kafkaTemplate.send(KafkaTopics.PIPELINE_COMMANDS,
                        PipelineCommandEvent.builder().pipelineId(pid).command("STOP").timestamp(Instant.now()).build());
            }
        }
    }
}
