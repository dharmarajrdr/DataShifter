package com.datashifter.pipeline.services.implementations;

import com.datashifter.common.dtos.WorkflowDtos.*;
import com.datashifter.common.enums.*;
import com.datashifter.common.events.KafkaTopics;
import com.datashifter.common.events.PipelineEvents.*;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.exceptions.ResourceNotFoundException;
import com.datashifter.common.models.*;
import com.datashifter.common.repositories.CommonWorkflowEdgeRepository;
import com.datashifter.common.repositories.CommonWorkflowNodeRepository;
import com.datashifter.common.repositories.CommonWorkflowRepository;
import com.datashifter.common.security.UserContext;
import com.datashifter.pipeline.repositories.PipelineRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;

@Component
@RequiredArgsConstructor
@Slf4j
public class WorkflowExecutionHelper {

    private final CommonWorkflowRepository workflowRepository;
    private final CommonWorkflowNodeRepository nodeRepository;
    private final CommonWorkflowEdgeRepository edgeRepository;
    private final PipelineRepository pipelineRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final WorkflowDataValidationService dataValidationService;
    private final WorkflowCanvasHelper canvasHelper;
    private final WorkflowActionHelper actionHelper;
    private final WorkflowFailureHandler failureHandler;
    private final WorkflowStatusPublisher statusPublisher;
    private final WorkflowMapper workflowMapper;

    public WorkflowResponse performAction(Workflow workflow, WorkflowActionRequest request) {
        if (request == null || request.getAction() == null) {
            throw new DatashifterException("Workflow action is required.");
        }

        List<WorkflowNode> nodes = nodeRepository.findByWorkflow_Id(workflow.getId());
        List<WorkflowEdge> edges = edgeRepository.findByWorkflow_Id(workflow.getId());
        Map<String, Pipeline> pipelineMap = canvasHelper.loadPipelinesMap(nodes);
        WorkflowCanvasHelper.TopologyAnalysis topology = canvasHelper.analyzeTopology(nodes, edges, pipelineMap);

        switch (request.getAction()) {
            case START, RERUN_FAILED_STAGE, RERUN_FROM_CHECKPOINT ->
                    actionHelper.startOrRerunWorkflow(workflow, request.getAction(), nodes, edges, pipelineMap, topology);
            case PAUSE -> actionHelper.pauseWorkflow(workflow, pipelineMap);
            case RESUME -> actionHelper.resumeWorkflow(workflow, pipelineMap);
            case STOP -> actionHelper.stopWorkflow(workflow, pipelineMap);
            default -> throw new DatashifterException("Unsupported workflow action: " + request.getAction());
        }

        statusPublisher.publishWorkflowStatus(workflow, nodes);
        return workflowMapper.toFullResponse(workflow);
    }

    public void onPipelineStatusChanged(StatusChangeEvent event) {
        if (event == null || event.getPipelineId() == null || event.getNewStatus() == null) {
            return;
        }

        String pipelineId = event.getPipelineId();
        PipelineStatus newStatus = event.getNewStatus();

        var nodeOpt = nodeRepository.findByPipelineIdWithWorkflow(pipelineId);
        if (nodeOpt.isEmpty()) {
            return;
        }

        Workflow workflow = nodeOpt.get().getWorkflow();
        if (workflow.getStatus() != WorkflowStatus.RUNNING) {
            return;
        }

        pipelineRepository.findById(pipelineId).ifPresent(p -> {
            if (p.getStatus() != newStatus) {
                p.setStatus(newStatus);
                pipelineRepository.save(p);
            }
        });

        if (newStatus != PipelineStatus.COMPLETED && newStatus != PipelineStatus.ERRORED) {
            return;
        }

        List<WorkflowNode> allNodes = nodeRepository.findByWorkflow_Id(workflow.getId());
        Map<String, Pipeline> pipelineMap = new HashMap<>(canvasHelper.loadPipelinesMap(allNodes));
        pipelineRepository.findById(pipelineId).ifPresent(p -> pipelineMap.put(pipelineId, p));

        List<WorkflowEdge> allEdges = canvasHelper.mergeEdges(
                edgeRepository.findByWorkflow_Id(workflow.getId()),
                edgeRepository.findByWorkflow_IdAndSourcePipelineId(workflow.getId(), pipelineId));
        List<WorkflowEdge> outgoingEdges = allEdges.stream()
                .filter(e -> pipelineId.equals(e.getSourcePipelineId()))
                .toList();

        if (newStatus == PipelineStatus.COMPLETED) {
            Pipeline completedPipeline = pipelineMap.get(pipelineId);
            for (WorkflowEdge edge : outgoingEdges) {
                if (edge.isDataValidationEnabled()) {
                    evaluateEdgeDataValidation(workflow, edge, completedPipeline);
                }
            }
            for (WorkflowEdge edge : outgoingEdges) {
                String nextPipelineId = edge.getTargetPipelineId();
                if (canTriggerSuccessor(nextPipelineId, allEdges, pipelineMap)) {
                    log.info("Workflow '{}': pipeline '{}' completed. Triggering successor pipeline '{}'.",
                            workflow.getName(), pipelineId, nextPipelineId);
                    triggerSuccessorPipeline(workflow, allNodes, nextPipelineId, pipelineMap, pipelineId);
                }
            }
            finalizeOrUpdateWorkflowExecutionState(workflow, allNodes, pipelineMap);
        } else {
            failureHandler.handleErroredPipeline(workflow, pipelineId, allNodes, allEdges, outgoingEdges, pipelineMap, this);
        }
    }

    public boolean canTriggerSuccessor(String targetPipelineId, List<WorkflowEdge> allEdges, Map<String, Pipeline> pipelineMap) {
        return canTriggerSuccessorInternal(targetPipelineId, null, allEdges, pipelineMap);
    }

    public boolean canTriggerSuccessorAfterStoppedNode(
            String downstreamPipelineId, String stoppedPipelineId, List<WorkflowEdge> allEdges, Map<String, Pipeline> pipelineMap) {
        return canTriggerSuccessorInternal(downstreamPipelineId, stoppedPipelineId, allEdges, pipelineMap);
    }

    private boolean canTriggerSuccessorInternal(
            String targetPipelineId, String skippedPredId, List<WorkflowEdge> allEdges, Map<String, Pipeline> pipelineMap) {
        Pipeline target = resolvePipeline(targetPipelineId, pipelineMap);
        if (target != null && (target.getStatus() == PipelineStatus.RUNNING || target.getStatus() == PipelineStatus.COMPLETED)) {
            return false;
        }
        List<WorkflowEdge> incomingEdges = allEdges.stream()
                .filter(e -> targetPipelineId.equals(e.getTargetPipelineId()))
                .toList();

        for (WorkflowEdge inEdge : incomingEdges) {
            String predId = inEdge.getSourcePipelineId();
            if (skippedPredId != null && predId.equals(skippedPredId)) {
                continue;
            }
            Pipeline pred = resolvePipeline(predId, pipelineMap);
            if (pred == null) return false;

            PipelineStatus predStatus = pred.getStatus();
            if (predStatus == PipelineStatus.COMPLETED) {
                if (inEdge.isDataValidationEnabled()) {
                    String valStatus = inEdge.getDataValidationStatus();
                    if ("WAITING_APPROVAL".equals(valStatus) || "REJECTED".equals(valStatus)) {
                        return false;
                    }
                    if ("FAILED".equals(valStatus) && inEdge.getOnDataMismatchAction() != DataValidationMismatchAction.WARN_AND_CONTINUE) {
                        return false;
                    }
                }
                continue;
            }
            if (predStatus == PipelineStatus.ERRORED && effectiveFailureAction(inEdge) == WorkflowFailureAction.CONTINUE_PIPELINE) {
                continue;
            }
            return false;
        }
        return true;
    }

    public void finalizeOrUpdateWorkflowExecutionState(Workflow workflow, List<WorkflowNode> allNodes, Map<String, Pipeline> pipelineMap) {
        if (workflow.getStatus() != WorkflowStatus.RUNNING) {
            return;
        }

        List<Pipeline> runningPipelines = new ArrayList<>();
        boolean anyFailed = false;
        for (WorkflowNode n : allNodes) {
            Pipeline p = resolvePipeline(n.getPipelineId(), pipelineMap);
            if (p == null) continue;
            if (p.getStatus() == PipelineStatus.RUNNING) {
                runningPipelines.add(p);
            } else if (p.getStatus() == PipelineStatus.ERRORED) {
                anyFailed = true;
            }
        }

        if (!runningPipelines.isEmpty()) {
            boolean currentStillRunning = workflow.getCurrentPipelineId() != null
                    && runningPipelines.stream().anyMatch(p -> p.getId().equals(workflow.getCurrentPipelineId()));
            if (!currentStillRunning) {
                workflow.setCurrentPipelineId(runningPipelines.get(0).getId());
            }
            workflowRepository.save(workflow);
            statusPublisher.publishWorkflowStatus(workflow, allNodes);
        } else {
            List<WorkflowEdge> wfEdges = edgeRepository.findByWorkflow_Id(workflow.getId());
            boolean anyWaitingApproval = wfEdges.stream().anyMatch(e -> "WAITING_APPROVAL".equals(e.getDataValidationStatus()));
            boolean anyRejected = wfEdges.stream().anyMatch(e -> "REJECTED".equals(e.getDataValidationStatus()));
            if (anyWaitingApproval) {
                workflow.setStatus(WorkflowStatus.PAUSED);
                workflow.setCurrentPipelineId(null);
                workflowRepository.save(workflow);
                statusPublisher.publishWorkflowStatus(workflow, allNodes);
                log.info("Workflow '{}' paused waiting for data validation approval", workflow.getName());
            } else {
                workflow.setStatus((anyFailed || anyRejected) ? WorkflowStatus.FAILED : WorkflowStatus.COMPLETED);
                workflow.setCurrentPipelineId(null);
                workflowRepository.save(workflow);
                statusPublisher.publishWorkflowStatus(workflow, allNodes);
                log.info("Workflow '{}' finished with status {}", workflow.getName(), workflow.getStatus());
            }
        }
    }

    public void triggerSuccessorPipeline(
            Workflow workflow, List<WorkflowNode> allNodes, String nextPipelineId,
            Map<String, Pipeline> pipelineMap, String upstreamPipelineId) {
        WorkflowNode nextNode = allNodes.stream()
                .filter(n -> n.getPipelineId().equals(nextPipelineId))
                .findFirst()
                .orElse(null);

        Pipeline nextPipeline = resolvePipeline(nextPipelineId, pipelineMap);
        if (nextNode == null || nextPipeline == null) {
            workflow.setStatus(WorkflowStatus.FAILED);
            workflow.setCurrentPipelineId(null);
            workflowRepository.save(workflow);
            statusPublisher.publishWorkflowStatus(workflow, allNodes);
            return;
        }

        if (nextPipeline.getPipelineMode() == PipelineMode.CDC) {
            String sourcePid = upstreamPipelineId;
            if (sourcePid == null) {
                List<WorkflowEdge> incoming = edgeRepository.findByWorkflow_Id(workflow.getId()).stream()
                        .filter(e -> nextPipelineId.equals(e.getTargetPipelineId()))
                        .toList();
                if (!incoming.isEmpty()) sourcePid = incoming.get(0).getSourcePipelineId();
            }
            if (sourcePid != null) {
                Pipeline upstreamPipeline = resolvePipeline(sourcePid, pipelineMap);
                if (upstreamPipeline != null && upstreamPipeline.getCdcStartingScn() != null && !upstreamPipeline.getCdcStartingScn().isBlank()) {
                    if (nextPipeline.getCdcStartingScn() == null || nextPipeline.getCdcStartingScn().isBlank()) {
                        nextPipeline.setCdcStartingScn(upstreamPipeline.getCdcStartingScn());
                        log.info("Workflow '{}': Injected snapshot SCN '{}' from upstream batch pipeline '{}' into downstream CDC pipeline '{}'.",
                                workflow.getName(), upstreamPipeline.getCdcStartingScn(), upstreamPipeline.getId(), nextPipeline.getId());
                    }
                }
            }
        }

        nextPipeline.setStatus(PipelineStatus.RUNNING);
        pipelineRepository.save(nextPipeline);
        pipelineMap.put(nextPipelineId, nextPipeline);

        workflow.setCurrentPipelineId(nextPipeline.getId());
        workflowRepository.save(workflow);

        kafkaTemplate.send(KafkaTopics.PIPELINE_JOBS,
                PipelineJobEvent.builder().pipelineId(nextPipeline.getId()).action("START").timestamp(Instant.now()).build());
        statusPublisher.publishWorkflowStatus(workflow, allNodes);
    }

    public WorkflowResponse resolveEdgeDataValidation(Workflow workflow, String edgeId, boolean approve) {
        UserContext.assertPermission(Permissions.WORKFLOW_RUN);
        workflowMapper.assertWorkflowPermission(workflow, workflow.getApproverUserIds(), "approve or reject data validation");
        WorkflowEdge edge = edgeRepository.findById(edgeId)
                .orElseThrow(() -> new ResourceNotFoundException("WorkflowEdge", edgeId));
        if (!workflow.getId().equals(edge.getWorkflow().getId())) {
            throw new IllegalArgumentException("Edge does not belong to workflow " + workflow.getId());
        }

        edge.setDataValidationStatus(approve ? "APPROVED" : "REJECTED");
        String resolvedBy = UserContext.getCurrentEmail();
        edge.setDataValidationResolvedBy(resolvedBy != null ? resolvedBy : UserContext.getCurrentUserId());
        edge.setDataValidationResolvedAt(Instant.now().toString());
        edgeRepository.save(edge);

        List<WorkflowNode> allNodes = nodeRepository.findByWorkflow_Id(workflow.getId());
        Map<String, Pipeline> pipelineMap = new HashMap<>(canvasHelper.loadPipelinesMap(allNodes));
        List<WorkflowEdge> allEdges = edgeRepository.findByWorkflow_Id(workflow.getId());

        if (workflow.getStatus() == WorkflowStatus.PAUSED) {
            workflow.setStatus(WorkflowStatus.RUNNING);
            workflowRepository.save(workflow);
        }
        if (approve) {
            String nextPipelineId = edge.getTargetPipelineId();
            if (canTriggerSuccessor(nextPipelineId, allEdges, pipelineMap)) {
                triggerSuccessorPipeline(workflow, allNodes, nextPipelineId, pipelineMap, edge.getSourcePipelineId());
            }
        } else {
            log.info("Workflow '{}': data validation rejected on edge {} -> {}. Skipping downstream path.",
                    workflow.getName(), edge.getSourcePipelineId(), edge.getTargetPipelineId());
        }

        finalizeOrUpdateWorkflowExecutionState(workflow, allNodes, pipelineMap);
        statusPublisher.publishWorkflowStatus(workflow, allNodes);
        return workflowMapper.toFullResponse(workflow);
    }

    public void evaluateEdgeDataValidation(Workflow workflow, WorkflowEdge edge, Pipeline sourcePipeline) {
        List<DataValidationTestCaseDto> testCases = workflowMapper.deserializeTestCases(edge.getDataValidationTestCases());
        if (testCases.isEmpty()) {
            edge.setDataValidationStatus("PASSED");
            edge.setDataValidationResults("[]");
            edgeRepository.save(edge);
            return;
        }
        List<DataValidationResultDto> results = dataValidationService.executeTestCases(sourcePipeline, testCases);
        boolean allPassed = results.stream().allMatch(DataValidationResultDto::isPassed);
        edge.setDataValidationResults(workflowMapper.serializeJson(results));

        if (allPassed) {
            edge.setDataValidationStatus("PASSED");
        } else {
            DataValidationMismatchAction action = edge.getOnDataMismatchAction() != null
                    ? edge.getOnDataMismatchAction()
                    : DataValidationMismatchAction.FAIL_WORKFLOW;
            switch (action) {
                case PAUSE_FOR_APPROVAL -> {
                    edge.setDataValidationStatus("WAITING_APPROVAL");
                    edge.setDataValidationRequestedAt(Instant.now().toString());
                }
                case WARN_AND_CONTINUE, FAIL_WORKFLOW -> edge.setDataValidationStatus("FAILED");
            }
        }
        edgeRepository.save(edge);
    }

    public WorkflowFailureAction effectiveFailureAction(WorkflowEdge edge) {
        return edge.getOnFailureAction() != null ? edge.getOnFailureAction() : WorkflowFailureAction.STOP_WORKFLOW;
    }

    public Pipeline resolvePipeline(String pipelineId, Map<String, Pipeline> pipelineMap) {
        Pipeline p = pipelineMap.get(pipelineId);
        if (p == null) {
            p = pipelineRepository.findById(pipelineId).orElse(null);
            if (p != null) pipelineMap.put(pipelineId, p);
        }
        return p;
    }
}
