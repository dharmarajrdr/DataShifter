package com.datashifter.pipeline.services.implementations;

import com.datashifter.common.dtos.PipelineDtos.PipelineSummaryResponse;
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
import com.datashifter.common.services.SubscriptionLimitChecker;
import com.datashifter.pipeline.repositories.NamespaceRepository;
import com.datashifter.pipeline.repositories.PipelineRepository;
import com.datashifter.pipeline.services.interfaces.CdcCheckpointService;
import com.datashifter.pipeline.services.interfaces.WorkflowService;
import com.datashifter.pipeline.state.LifecycleState;
import com.datashifter.pipeline.state.LifecycleStateFactory;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class WorkflowServiceImpl implements WorkflowService {

    private final CommonWorkflowRepository workflowRepository;
    private final CommonWorkflowNodeRepository nodeRepository;
    private final CommonWorkflowEdgeRepository edgeRepository;
    private final PipelineRepository pipelineRepository;
    private final NamespaceRepository namespaceRepository;
    private final EntityManager entityManager;
    private final SubscriptionLimitChecker limitChecker;
    private final WorkflowExecutionHelper executionHelper;
    private final WorkflowCanvasHelper canvasHelper;
    private final WorkflowCloneHelper cloneHelper;
    private final WorkflowValidationHelper validationHelper;
    private final WorkflowStatusPublisher statusPublisher;
    private final WorkflowMapper workflowMapper;

    @Override
    @Transactional
    @Tool(description = "Create a new DAG workflow orchestrating multiple pipelines with optional initial nodes and directed dependency edges.")
    public WorkflowResponse create(
            @ToolParam(description = "Workflow creation request with name, description, namespaceId, nodes, and edges") CreateWorkflowRequest req) {
        String orgId = UserContext.getCurrentOrgId();
        String trimmedName = req.getName().trim();
        if (workflowRepository.existsByOrgIdAndNameIgnoreCase(orgId, trimmedName)) {
            throw new DatashifterException("A workflow with the name '" + trimmedName + "' already exists.");
        }
        limitChecker.assertCanCreateWorkflow(orgId, workflowRepository.countByOrgId(orgId));

        Namespace namespace = (req.getNamespaceId() != null && !req.getNamespaceId().isBlank())
                ? namespaceRepository.findById(req.getNamespaceId()).orElse(null)
                : null;

        String userId = UserContext.getCurrentUserId();
        AppUser createdBy = entityManager.getReference(AppUser.class, userId);

        Workflow workflow = Workflow.builder()
                .orgId(orgId)
                .namespace(namespace)
                .name(trimmedName)
                .description(req.getDescription())
                .status(WorkflowStatus.DRAFT)
                .createdBy(createdBy)
                .approverUserIds(workflowMapper.serializeJson(List.of(userId)))
                .runnerUserIds(workflowMapper.serializeJson(List.of(userId)))
                .editorUserIds(workflowMapper.serializeJson(List.of(userId)))
                .build();

        workflow = workflowRepository.save(workflow);

        if ((req.getNodes() != null && !req.getNodes().isEmpty())
                || (req.getEdges() != null && !req.getEdges().isEmpty())) {
            canvasHelper.applyCanvasState(workflow, req.getNodes(), req.getEdges());
        }

        return workflowMapper.toFullResponse(workflow);
    }

    @Override
    @Transactional
    @Tool(description = "Update a workflow's name, description, namespaceId, or DAG nodes and edges by workflow ID.")
    public WorkflowResponse update(
            @ToolParam(description = "The unique ID of the workflow to update") String id,
            @ToolParam(description = "Updated workflow fields including name, description, namespaceId, nodes, and edges") UpdateWorkflowRequest req) {
        Workflow workflow = findEntity(id);
        workflowMapper.assertWorkflowPermission(workflow, workflow.getEditorUserIds(), "edit this workflow");
        LifecycleState state = LifecycleStateFactory.fromWorkflowStatus(workflow.getStatus());
        if (!state.canEdit()) {
            throw new IllegalStateException("Cannot edit workflow while in state: " + state.getName());
        }
        assertNotRunningOrPaused(workflow, "Cannot update workflow while it is running or paused.");

        if (req.getName() != null && !req.getName().isBlank()) {
            String trimmedName = req.getName().trim();
            if (workflowRepository.existsByOrgIdAndNameIgnoreCaseAndIdNot(workflow.getOrgId(), trimmedName, workflow.getId())) {
                throw new DatashifterException("A workflow with the name '" + trimmedName + "' already exists.");
            }
            workflow.setName(trimmedName);
        }
        if (req.getDescription() != null) {
            workflow.setDescription(req.getDescription());
        }
        if (req.getNamespaceId() != null) {
            workflow.setNamespace(req.getNamespaceId().isBlank()
                    ? null
                    : namespaceRepository.findById(req.getNamespaceId()).orElse(null));
        }
        if (req.getApproverUserIds() != null || req.getRunnerUserIds() != null || req.getEditorUserIds() != null) {
            workflowMapper.assertIsWorkflowCreator(workflow);
            String creatorId = workflow.getCreatedBy() != null ? workflow.getCreatedBy().getId() : null;
            if (req.getApproverUserIds() != null) {
                workflow.setApproverUserIds(workflowMapper.serializeJson(workflowMapper.ensureCreatorIncluded(req.getApproverUserIds(), creatorId)));
            }
            if (req.getRunnerUserIds() != null) {
                workflow.setRunnerUserIds(workflowMapper.serializeJson(workflowMapper.ensureCreatorIncluded(req.getRunnerUserIds(), creatorId)));
            }
            if (req.getEditorUserIds() != null) {
                workflow.setEditorUserIds(workflowMapper.serializeJson(workflowMapper.ensureCreatorIncluded(req.getEditorUserIds(), creatorId)));
            }
        }

        if (req.getNodes() != null || req.getEdges() != null) {
            canvasHelper.applyCanvasState(
                    workflow,
                    req.getNodes() != null ? req.getNodes() : List.of(),
                    req.getEdges() != null ? req.getEdges() : List.of());
        } else {
            canvasHelper.refreshDerivedStatus(workflow);
            workflow = workflowRepository.save(workflow);
        }

        return workflowMapper.toFullResponse(workflow);
    }

    @Override
    @Transactional
    @Tool(description = "Save the DAG canvas layout (pipeline nodes and directed dependency edges) for a workflow and validate DAG topology.")
    public WorkflowResponse saveCanvas(
            @ToolParam(description = "The unique ID of the workflow") String id,
            @ToolParam(description = "Canvas state containing pipeline nodes (pipelineId, positionX, positionY) and directed edges (sourcePipelineId, targetPipelineId)") SaveWorkflowCanvasRequest req) {
        Workflow workflow = findEntity(id);
        assertNotRunningOrPaused(workflow, "Cannot modify workflow steps while the workflow is running or paused.");
        canvasHelper.applyCanvasState(
                workflow,
                req.getNodes() != null ? req.getNodes() : List.of(),
                req.getEdges() != null ? req.getEdges() : List.of());
        return workflowMapper.toFullResponse(workflow);
    }

    @Override
    @Transactional
    @Tool(description = "Add one or more validated pipelines as nodes to an existing workflow.")
    public WorkflowResponse addPipelines(
            @ToolParam(description = "The unique ID of the workflow") String id,
            @ToolParam(description = "Request containing list of pipelineIds to add to the workflow") AddWorkflowPipelinesRequest req) {
        Workflow workflow = findEntity(id);
        assertNotRunningOrPaused(workflow, "Cannot add pipelines while the workflow is running or paused.");

        if (req.getPipelineIds() == null || req.getPipelineIds().isEmpty()) {
            return workflowMapper.toFullResponse(workflow);
        }

        List<WorkflowNode> existingNodes = nodeRepository.findByWorkflow_Id(id);
        Set<String> existingIds = existingNodes.stream()
                .map(WorkflowNode::getPipelineId)
                .collect(Collectors.toSet());

        double baseY = existingNodes.stream()
                .mapToDouble(n -> n.getPositionY() != null ? n.getPositionY() : 60.0)
                .max()
                .orElse(-80.0) + 140.0;

        int index = 0;
        for (String pipelineId : req.getPipelineIds()) {
            if (existingIds.contains(pipelineId)) continue;
            canvasHelper.validatePipelineEligibleForWorkflow(pipelineId, id);
            nodeRepository.save(WorkflowNode.builder()
                    .workflow(workflow)
                    .pipelineId(pipelineId)
                    .positionX(280.0)
                    .positionY(baseY + (index * 140.0))
                    .build());
            existingIds.add(pipelineId);
            index++;
        }

        canvasHelper.refreshDerivedStatus(workflow);
        workflow = workflowRepository.save(workflow);
        statusPublisher.publishWorkflowStatus(workflow, nodeRepository.findByWorkflow_Id(id));
        return workflowMapper.toFullResponse(workflow);
    }

    @Override
    @Transactional
    @Tool(description = "Remove a pipeline node and its connected edges from a workflow.")
    public WorkflowResponse removePipeline(
            @ToolParam(description = "The unique ID of the workflow") String id,
            @ToolParam(description = "The unique ID of the pipeline to remove from the workflow") String pipelineId) {
        Workflow workflow = findEntity(id);
        assertNotRunningOrPaused(workflow, "Cannot remove a pipeline while the workflow is running or paused.");

        for (WorkflowEdge edge : edgeRepository.findByWorkflow_Id(id)) {
            if (edge.getSourcePipelineId().equals(pipelineId) || edge.getTargetPipelineId().equals(pipelineId)) edgeRepository.delete(edge);
        }
        edgeRepository.flush();
        nodeRepository.findByPipelineId(pipelineId).ifPresent(node -> {
            if (node.getWorkflow().getId().equals(id)) nodeRepository.delete(node);
        });
        nodeRepository.flush();

        canvasHelper.refreshDerivedStatus(workflow);
        workflow = workflowRepository.save(workflow);
        statusPublisher.publishWorkflowStatus(workflow, nodeRepository.findByWorkflow_Id(id));
        return workflowMapper.toFullResponse(workflow);
    }

    @Override
    @Transactional(readOnly = true)
    @Tool(description = "Get full details of a workflow by ID, including its status, DAG pipeline nodes, directed dependency edges, topological execution order, and any topology validation errors.")
    public WorkflowResponse getById(
            @ToolParam(description = "The unique ID of the workflow") String id) {
        return workflowMapper.toFullResponse(findEntity(id));
    }

    @Override
    @Transactional(readOnly = true)
    @Tool(description = "List all workflows in the current organization with their summary status, pipeline count, progress, and namespace.")
    public List<WorkflowSummaryResponse> getAll() {
        String orgId = UserContext.getCurrentOrgId();
        return workflowRepository.findByOrgIdOrderByCreatedAtDesc(orgId).stream()
                .map(workflowMapper::toSummaryResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    @Tool(description = "List all validated pipelines in the organization that are eligible to be added to a workflow (not locked to another workflow).")
    public List<PipelineSummaryResponse> getEligiblePipelines(
            @ToolParam(description = "Optional workflow ID when editing an existing workflow") String workflowId) {
        String orgId = UserContext.getCurrentOrgId();
        return pipelineRepository.findByOrgId(orgId).stream()
                .filter(p -> {
                    var nodeOpt = nodeRepository.findByPipelineIdWithWorkflow(p.getId());
                    if (nodeOpt.isPresent()) {
                        return workflowId != null && workflowId.equals(nodeOpt.get().getWorkflow().getId());
                    }
                    return p.getStatus() == PipelineStatus.VALIDATED;
                })
                .map(p -> {
                    AppUser createdBy = p.getCreatedBy();
                    return PipelineSummaryResponse.builder()
                            .id(p.getId())
                            .name(p.getName())
                            .status(p.getStatus())
                            .sourceConnectionId(p.getSourceConnectionId())
                            .targetConnectionId(p.getTargetConnectionId())
                            .tableCount(p.getPipelineTables().size())
                            .namespaceId(p.getNamespace() != null ? p.getNamespace().getId() : null)
                            .namespaceName(p.getNamespace() != null ? p.getNamespace().getName() : null)
                            .ownerName(createdBy != null ? createdBy.getFullName() : "Unknown")
                            .ownerColor(createdBy != null ? createdBy.getAvatarColor() : "#000000")
                            .createdAt(p.getCreatedAt())
                            .build();
                })
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    @Tool(description = "Delete a workflow by ID if it is not currently running or paused.")
    public void delete(
            @ToolParam(description = "The unique ID of the workflow to delete") String id) {
        delete(id, false);
    }

    @Override
    @Transactional
    @Tool(name = "deleteWorkflowWithPipelines", description = "Delete a workflow by ID and optionally delete its associated pipelines if it is not currently running or paused.")
    public void delete(
            @ToolParam(description = "The unique ID of the workflow to delete") String id,
            @ToolParam(description = "Whether to also delete the pipelines belonging to this workflow") boolean deletePipelines) {
        Workflow workflow = findEntity(id);
        assertNotRunningOrPaused(workflow, "Cannot delete a running or paused workflow. Stop it first.");
        List<String> pipelineIds = deletePipelines
                ? nodeRepository.findByWorkflow_Id(id).stream()
                        .map(WorkflowNode::getPipelineId)
                        .distinct()
                        .toList()
                : Collections.emptyList();
        if (deletePipelines && !pipelineIds.isEmpty()) {
            String currentUserId = UserContext.getCurrentUserId();
            boolean hasForeign = pipelineRepository.findAllById(pipelineIds).stream()
                    .anyMatch(p -> p.getCreatedBy() != null && !p.getCreatedBy().getId().equals(currentUserId));
            if (hasForeign) {
                throw new DatashifterException("Cannot delete pipelines created by other users.");
            }
        }
        edgeRepository.deleteByWorkflow_Id(id);
        nodeRepository.deleteByWorkflow_Id(id);
        workflowRepository.delete(workflow);
        for (String pipelineId : pipelineIds) {
            pipelineRepository.deleteById(pipelineId);
        }
    }

    @Override
    @Transactional
    @Tool(description = "Execute a lifecycle action on a workflow (START, PAUSE, RESUME, STOP, RERUN_FAILED_STAGE, RERUN_FROM_CHECKPOINT).")
    public WorkflowResponse performAction(
            @ToolParam(description = "The unique ID of the workflow") String id,
            @ToolParam(description = "The workflow action request containing action (START, PAUSE, RESUME, STOP, RERUN_FAILED_STAGE, RERUN_FROM_CHECKPOINT)") WorkflowActionRequest request) {
        if (request != null && request.getAction() == WorkflowAction.VALIDATE_PIPELINES) {
            return validatePipelines(id);
        }
        return executionHelper.performAction(findEntity(id), request);
    }

    @Override
    @Transactional
    @Tool(description = "Validate all unvalidated pipelines belonging to a workflow and refresh workflow readiness status.")
    public WorkflowResponse validatePipelines(@ToolParam(description = "Workflow ID") String id) {
        return validationHelper.validatePipelines(findEntity(id));
    }

    @KafkaListener(topics = KafkaTopics.PIPELINE_STATUS, groupId = "pipeline-service-workflow")
    @Transactional
    public void handlePipelineStatusChange(StatusChangeEvent event) {
        executionHelper.onPipelineStatusChanged(event);
    }

    @Override
    @Transactional
    public void syncWorkflowStatusForPipeline(String pipelineId) {
        nodeRepository.findByPipelineIdWithWorkflow(pipelineId).ifPresent(node -> {
            Workflow workflow = node.getWorkflow();
            WorkflowStatus prevStatus = workflow.getStatus();
            canvasHelper.refreshDerivedStatus(workflow);
            workflow = workflowRepository.save(workflow);
            statusPublisher.publishWorkflowStatus(workflow, nodeRepository.findByWorkflow_Id(workflow.getId()));
            if (prevStatus != workflow.getStatus()) {
                log.info("Synced workflow '{}' ({}) status from {} to {} after pipeline {} update",
                        workflow.getName(), workflow.getId(), prevStatus, workflow.getStatus(), pipelineId);
            }
        });
    }

    @Override
    @Transactional
    @Tool(description = "Clone an existing workflow by ID, creating a new copy with cloned nodes and edges.")
    public WorkflowResponse cloneWorkflow(
            @ToolParam(description = "The unique ID of the workflow to clone") String id) {
        return cloneHelper.cloneWorkflow(findEntity(id));
    }

    @Override
    @Transactional
    @Tool(description = "Approve or reject a pending data validation gate on a workflow edge to continue or halt downstream execution.")
    public WorkflowResponse resolveEdgeDataValidation(
            @ToolParam(description = "The unique ID of the workflow") String workflowId,
            @ToolParam(description = "The unique ID of the workflow edge awaiting data validation") String edgeId,
            @ToolParam(description = "True to approve and continue execution, false to reject") boolean approve) {
        return executionHelper.resolveEdgeDataValidation(findEntity(workflowId), edgeId, approve);
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private CdcCheckpointService cdcCheckpointService;

    @Override
    @Transactional
    public WorkflowResponse deploy(String id, String deploymentGroupId) {
        Workflow workflow = findEntity(id);
        LifecycleState nextState = LifecycleStateFactory.fromWorkflowStatus(workflow.getStatus()).deploy();
        workflow.setStatus(LifecycleStateFactory.toWorkflowStatus(nextState));
        workflow.setDeploymentGroupId(deploymentGroupId);
        workflow.setLastDeploymentGroupId(deploymentGroupId);

        List<String> pipelineIds = nodeRepository.findByWorkflow_Id(id).stream()
                .map(WorkflowNode::getPipelineId)
                .filter(Objects::nonNull)
                .toList();
        if (!pipelineIds.isEmpty()) {
            List<Pipeline> childPipelines = pipelineRepository.findAllById(pipelineIds);
            childPipelines.forEach(pipeline -> {
                pipeline.setStatus(com.datashifter.common.enums.PipelineStatus.DEPLOYED);
                pipeline.setDeploymentGroupId(deploymentGroupId);
                pipeline.setLastDeploymentGroupId(deploymentGroupId);
            });
            pipelineRepository.saveAll(childPipelines);
        }

        return workflowMapper.toFullResponse(workflowRepository.save(workflow));
    }

    @Override
    @Transactional
    public WorkflowResponse undeploy(String id) {
        Workflow workflow = findEntity(id);
        LifecycleState nextState = LifecycleStateFactory.fromWorkflowStatus(workflow.getStatus()).undeploy();
        List<WorkflowNode> nodes = nodeRepository.findByWorkflow_Id(id);
        if (cdcCheckpointService != null) {
            nodes.forEach(node -> cdcCheckpointService.clearCheckpoint(node.getPipelineId()));
        }

        List<String> pipelineIds = nodes.stream()
                .map(WorkflowNode::getPipelineId)
                .filter(Objects::nonNull)
                .toList();
        if (!pipelineIds.isEmpty()) {
            List<Pipeline> childPipelines = pipelineRepository.findAllById(pipelineIds);
            childPipelines.forEach(pipeline -> {
                pipeline.setStatus(com.datashifter.common.enums.PipelineStatus.VALIDATED);
                pipeline.setDeploymentGroupId(null);
            });
            pipelineRepository.saveAll(childPipelines);
        }

        workflow.setStatus(LifecycleStateFactory.toWorkflowStatus(nextState));
        workflow.setDeploymentGroupId(null);
        return workflowMapper.toFullResponse(workflowRepository.save(workflow));
    }

    private Workflow findEntity(String id) {
        return workflowRepository.findByIdAndOrgId(id, UserContext.getCurrentOrgId())
                .orElseThrow(() -> new ResourceNotFoundException("Workflow", id));
    }

    private void assertNotRunningOrPaused(Workflow workflow, String message) {
        if (workflow.getStatus() == WorkflowStatus.RUNNING || workflow.getStatus() == WorkflowStatus.PAUSED) throw new DatashifterException(message);
    }
}
