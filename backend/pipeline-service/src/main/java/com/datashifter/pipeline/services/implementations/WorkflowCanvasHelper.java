package com.datashifter.pipeline.services.implementations;

import com.datashifter.common.dtos.WorkflowDtos.*;
import com.datashifter.common.enums.DataValidationMismatchAction;
import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.enums.WorkflowFailureAction;
import com.datashifter.common.enums.WorkflowStatus;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.exceptions.ResourceNotFoundException;
import com.datashifter.common.models.*;
import com.datashifter.common.repositories.CommonWorkflowEdgeRepository;
import com.datashifter.common.repositories.CommonWorkflowNodeRepository;
import com.datashifter.common.repositories.CommonWorkflowRepository;
import com.datashifter.common.security.UserContext;
import com.datashifter.pipeline.repositories.PipelineRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class WorkflowCanvasHelper {

    private final CommonWorkflowRepository workflowRepository;
    private final CommonWorkflowNodeRepository nodeRepository;
    private final CommonWorkflowEdgeRepository edgeRepository;
    private final PipelineRepository pipelineRepository;
    private final WorkflowDataValidationService dataValidationService;
    private final WorkflowStatusPublisher statusPublisher;
    private final ObjectMapper objectMapper;

    public static class TopologyAnalysis {
        public int chainCount;
        public boolean singleChainReady;
        public List<WorkflowNode> orderedNodes;
        public List<String> validationErrors;
    }

    public void applyCanvasState(Workflow workflow, List<WorkflowNodeInput> nodeInputs, List<WorkflowEdgeInput> edgeInputs) {
        List<WorkflowNodeInput> safeNodes = nodeInputs != null ? nodeInputs : List.of();
        List<WorkflowEdgeInput> safeEdges = edgeInputs != null ? edgeInputs : List.of();

        Set<String> requestedPipelineIds = new LinkedHashSet<>();
        for (WorkflowNodeInput ni : safeNodes) {
            if (ni.getPipelineId() == null || ni.getPipelineId().isBlank()) {
                throw new DatashifterException("Pipeline ID cannot be blank in workflow step.");
            }
            if (!requestedPipelineIds.add(ni.getPipelineId())) {
                throw new DatashifterException("Duplicate pipeline in workflow: " + ni.getPipelineId());
            }
        }

        Map<String, List<String>> adjList = new HashMap<>();
        Set<String> uniqueEdgeKeys = new HashSet<>();
        List<WorkflowEdgeInput> deduplicatedEdges = new ArrayList<>();

        for (WorkflowEdgeInput ei : safeEdges) {
            String src = ei.getSourcePipelineId();
            String tgt = ei.getTargetPipelineId();
            if (src == null || tgt == null || src.equals(tgt)) {
                throw new DatashifterException("Invalid link between pipelines.");
            }
            if (!requestedPipelineIds.contains(src) || !requestedPipelineIds.contains(tgt)) {
                throw new DatashifterException("Cannot link pipelines that are not part of this workflow.");
            }
            if (uniqueEdgeKeys.add(src + "->" + tgt)) {
                adjList.computeIfAbsent(src, k -> new ArrayList<>()).add(tgt);
                deduplicatedEdges.add(ei);
            }
        }

        Map<String, Integer> visitState = new HashMap<>();
        for (String startId : requestedPipelineIds) {
            if (visitState.getOrDefault(startId, 0) == 0 && hasCycleDfs(startId, adjList, visitState)) {
                throw new DatashifterException("Circular pipeline links are not allowed in a workflow.");
            }
        }

        for (String pid : requestedPipelineIds) {
            validatePipelineEligibleForWorkflow(pid, workflow.getId());
        }

        edgeRepository.deleteByWorkflow_Id(workflow.getId());
        edgeRepository.flush();

        List<WorkflowNode> existingNodes = nodeRepository.findByWorkflow_Id(workflow.getId());
        Map<String, WorkflowNode> existingByPid = existingNodes.stream()
                .collect(Collectors.toMap(WorkflowNode::getPipelineId, n -> n));

        for (WorkflowNode existing : existingNodes) {
            if (!requestedPipelineIds.contains(existing.getPipelineId())) {
                nodeRepository.delete(existing);
            }
        }
        nodeRepository.flush();

        int idx = 0;
        for (WorkflowNodeInput ni : safeNodes) {
            WorkflowNode node = existingByPid.get(ni.getPipelineId());
            double posX = ni.getPositionX() != null ? ni.getPositionX() : 280.0;
            double posY = ni.getPositionY() != null ? ni.getPositionY() : (60.0 + idx * 140.0);
            if (node == null) {
                node = WorkflowNode.builder()
                        .workflow(workflow)
                        .pipelineId(ni.getPipelineId())
                        .positionX(posX)
                        .positionY(posY)
                        .build();
            } else {
                node.setPositionX(posX);
                node.setPositionY(posY);
            }
            nodeRepository.save(node);
            idx++;
        }
        nodeRepository.flush();

        for (WorkflowEdgeInput ei : deduplicatedEdges) {
            boolean valEnabled = Boolean.TRUE.equals(ei.getDataValidationEnabled());
            List<DataValidationTestCaseDto> testCases = ei.getDataValidationTestCases() != null
                    ? ei.getDataValidationTestCases()
                    : List.of();
            if (valEnabled) {
                dataValidationService.validateTestCases(testCases);
            }
            WorkflowEdge edge = WorkflowEdge.builder()
                    .workflow(workflow)
                    .sourcePipelineId(ei.getSourcePipelineId())
                    .targetPipelineId(ei.getTargetPipelineId())
                    .onFailureAction(ei.getOnFailureAction() != null
                            ? ei.getOnFailureAction()
                            : WorkflowFailureAction.STOP_WORKFLOW)
                    .dataValidationEnabled(valEnabled)
                    .onDataMismatchAction(ei.getOnDataMismatchAction() != null
                            ? ei.getOnDataMismatchAction()
                            : DataValidationMismatchAction.FAIL_WORKFLOW)
                    .dataValidationTestCases(serializeJson(testCases))
                    .build();
            edgeRepository.save(edge);
        }
        edgeRepository.flush();

        refreshDerivedStatus(workflow);
        Workflow saved = workflowRepository.save(workflow);
        if (saved != null) {
            workflow = saved;
        }
        statusPublisher.publishWorkflowStatus(workflow, nodeRepository.findByWorkflow_Id(workflow.getId()));
    }

    private boolean hasCycleDfs(String current, Map<String, List<String>> adjList, Map<String, Integer> visitState) {
        visitState.put(current, 1);
        for (String neighbor : adjList.getOrDefault(current, List.of())) {
            int state = visitState.getOrDefault(neighbor, 0);
            if (state == 1 || (state == 0 && hasCycleDfs(neighbor, adjList, visitState))) {
                return true;
            }
        }
        visitState.put(current, 2);
        return false;
    }

    public Pipeline validatePipelineEligibleForWorkflow(String pipelineId, String currentWorkflowId) {
        Pipeline pipeline = pipelineRepository.findById(pipelineId)
                .orElseThrow(() -> new ResourceNotFoundException("Pipeline", pipelineId));

        String currentOrgId = UserContext.getCurrentOrgId();
        if (currentOrgId != null && pipeline.getCreatedBy() != null
                && pipeline.getCreatedBy().getOrganization() != null
                && !currentOrgId.equals(pipeline.getCreatedBy().getOrganization().getId())) {
            throw new DatashifterException("Pipeline not found or access denied: " + pipelineId);
        }

        var existingNodeOpt = nodeRepository.findByPipelineIdWithWorkflow(pipelineId);
        if (existingNodeOpt.isPresent()) {
            Workflow ownerWf = existingNodeOpt.get().getWorkflow();
            if (!ownerWf.getId().equals(currentWorkflowId)) {
                throw new DatashifterException(String.format(
                        "Pipeline '%s' already belongs to workflow '%s'. A pipeline can belong to at most one workflow.",
                        pipeline.getName(), ownerWf.getName()));
            }
            return pipeline;
        }

        if (pipeline.getStatus() != PipelineStatus.VALIDATED) {
            throw new DatashifterException(String.format(
                    "Pipeline '%s' must be in VALIDATED status before it can be added to a workflow (current status: %s).",
                    pipeline.getName(), pipeline.getStatus()));
        }
        return pipeline;
    }

    public void refreshDerivedStatus(Workflow workflow) {
        if (workflow.getStatus() == WorkflowStatus.RUNNING || workflow.getStatus() == WorkflowStatus.PAUSED) {
            return;
        }
        List<WorkflowNode> nodes = nodeRepository.findByWorkflow_Id(workflow.getId());
        List<WorkflowEdge> edges = edgeRepository.findByWorkflow_Id(workflow.getId());
        Map<String, Pipeline> pipelineMap = loadPipelinesMap(nodes);
        TopologyAnalysis analysis = analyzeTopology(nodes, edges, pipelineMap);

        if (nodes.isEmpty()) {
            workflow.setStatus(WorkflowStatus.DRAFT);
        } else if (analysis.singleChainReady) {
            workflow.setStatus(WorkflowStatus.READY);
        } else {
            workflow.setStatus(WorkflowStatus.DRAFT);
        }
    }

    public Map<String, Pipeline> loadPipelinesMap(List<WorkflowNode> nodes) {
        if (nodes == null || nodes.isEmpty()) {
            return Map.of();
        }
        List<String> ids = nodes.stream().map(WorkflowNode::getPipelineId).toList();
        return pipelineRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Pipeline::getId, p -> p, (a, b) -> a));
    }

    public List<WorkflowEdge> mergeEdges(List<WorkflowEdge> base, List<WorkflowEdge> extra) {
        Map<String, WorkflowEdge> merged = new LinkedHashMap<>();
        if (base != null) base.forEach(e -> merged.put(e.getSourcePipelineId() + "->" + e.getTargetPipelineId(), e));
        if (extra != null) extra.forEach(e -> merged.put(e.getSourcePipelineId() + "->" + e.getTargetPipelineId(), e));
        return new ArrayList<>(merged.values());
    }

    public TopologyAnalysis analyzeTopology(List<WorkflowNode> nodes, List<WorkflowEdge> edges, Map<String, Pipeline> pipelineMap) {
        TopologyAnalysis res = new TopologyAnalysis();
        res.validationErrors = new ArrayList<>();
        res.orderedNodes = new ArrayList<>();

        if (nodes == null || nodes.isEmpty()) {
            res.chainCount = 0;
            res.singleChainReady = false;
            res.validationErrors.add("Workflow must contain at least one pipeline.");
            return res;
        }

        Map<String, WorkflowNode> nodeByPid = new LinkedHashMap<>();
        Map<String, Integer> inDegree = new HashMap<>();
        for (WorkflowNode n : nodes) {
            nodeByPid.put(n.getPipelineId(), n);
            inDegree.put(n.getPipelineId(), 0);
        }

        Map<String, List<String>> outgoingMap = new HashMap<>();
        if (edges != null) {
            Set<String> seenEdges = new HashSet<>();
            for (WorkflowEdge e : edges) {
                String src = e.getSourcePipelineId();
                String tgt = e.getTargetPipelineId();
                if (nodeByPid.containsKey(src) && nodeByPid.containsKey(tgt) && !src.equals(tgt)
                        && seenEdges.add(src + "->" + tgt)) {
                    outgoingMap.computeIfAbsent(src, k -> new ArrayList<>()).add(tgt);
                    inDegree.put(tgt, inDegree.getOrDefault(tgt, 0) + 1);
                }
            }
        }

        Comparator<WorkflowNode> nodeOrderComparator = Comparator
                .comparing((WorkflowNode n) -> n.getPositionY() != null ? n.getPositionY() : 0.0)
                .thenComparing(n -> n.getPositionX() != null ? n.getPositionX() : 0.0)
                .thenComparing(n -> n.getCreatedAt() != null ? n.getCreatedAt() : Instant.EPOCH);

        List<WorkflowNode> heads = nodes.stream()
                .filter(n -> inDegree.getOrDefault(n.getPipelineId(), 0) == 0)
                .sorted(nodeOrderComparator)
                .toList();

        res.chainCount = heads.size();
        Set<String> visited = new HashSet<>();
        Deque<WorkflowNode> queue = new ArrayDeque<>(heads);

        while (!queue.isEmpty()) {
            WorkflowNode currNode = queue.poll();
            String currPid = currNode.getPipelineId();
            if (!visited.add(currPid)) continue;
            res.orderedNodes.add(currNode);

            List<WorkflowNode> readyChildren = new ArrayList<>();
            for (String childPid : outgoingMap.getOrDefault(currPid, List.of())) {
                int newDeg = inDegree.getOrDefault(childPid, 0) - 1;
                inDegree.put(childPid, newDeg);
                if (newDeg <= 0 && !visited.contains(childPid)) {
                    WorkflowNode childNode = nodeByPid.get(childPid);
                    if (childNode != null) readyChildren.add(childNode);
                }
            }
            readyChildren.sort(nodeOrderComparator);
            queue.addAll(readyChildren);
        }

        for (WorkflowNode n : nodes) {
            if (visited.add(n.getPipelineId())) {
                res.orderedNodes.add(n);
                res.chainCount++;
            }
        }

        if (res.chainCount > 1) {
            res.validationErrors.add(String.format(
                    "Workflow currently has %d disconnected chains. Link all pipelines into a single chain before running.",
                    res.chainCount));
        }

        for (WorkflowNode n : res.orderedNodes) {
            Pipeline p = pipelineMap.get(n.getPipelineId());
            if (p == null) {
                res.validationErrors.add("Missing pipeline: " + n.getPipelineId());
                continue;
            }
            if (p.getStatus() == PipelineStatus.DRAFT
                    || p.getStatus() == PipelineStatus.NOT_VALIDATED
                    || p.getStatus() == PipelineStatus.INVALID) {
                String detail = "";
                if (p.getValidationErrors() != null && !p.getValidationErrors().isBlank()) {
                    try {
                        List<String> pErrors = objectMapper.readValue(p.getValidationErrors(), new TypeReference<List<String>>() {});
                        detail = " (" + String.join(", ", pErrors) + ")";
                    } catch (Exception ex) {
                        detail = " (" + p.getValidationErrors() + ")";
                    }
                }
                res.validationErrors.add(String.format(
                        "Pipeline '%s' is in %s status and must be VALIDATED before starting the workflow.%s",
                        p.getName(), p.getStatus(), detail));
            }
        }

        res.singleChainReady = !nodes.isEmpty()
                && res.chainCount == 1
                && res.orderedNodes.size() == nodes.size()
                && res.validationErrors.isEmpty();

        return res;
    }

    private String serializeJson(Object value) {
        if (value == null) return null;
        try { return objectMapper.writeValueAsString(value); }
        catch (Exception e) { throw new IllegalStateException("Failed to serialize data validation JSON", e); }
    }
}
