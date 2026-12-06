package com.datashifter.ai.services;

import com.datashifter.common.dtos.AiDtos.PlanStepDto;
import com.datashifter.common.dtos.ConnectionDtos.ConnectionResponse;
import com.datashifter.common.dtos.ConnectionDtos.CreateConnectionRequest;
import com.datashifter.common.dtos.ConnectionDtos.UpdateConnectionRequest;
import com.datashifter.common.dtos.NamespaceDtos.CreateNamespaceRequest;
import com.datashifter.common.dtos.NamespaceDtos.NamespaceResponse;
import com.datashifter.common.dtos.PipelineDtos.*;
import com.datashifter.common.dtos.WorkflowDtos.*;
import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.connector.services.interfaces.ConnectionService;
import com.datashifter.monitor.services.interfaces.MonitorService;
import com.datashifter.pipeline.services.implementations.NamespaceService;
import com.datashifter.pipeline.services.interfaces.PipelineService;
import com.datashifter.pipeline.services.interfaces.WorkflowService;
import com.datashifter.udf.services.UdfRegistryService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Executes individual confirmed Beetel plan steps.
 */
@Component
@RequiredArgsConstructor
class BeetelToolExecutor {

    private final AgentPermissionService agentPermissionService;
    private final BeetelTargetResolver targetResolver;
    private final ConnectionService connectionService;
    private final PipelineService pipelineService;
    private final WorkflowService workflowService;
    private final NamespaceService namespaceService;
    private final MonitorService monitorService;
    private final UdfRegistryService udfRegistryService;
    private final ObjectMapper objectMapper;

    record StepExecutionOutcome(String summary, String entityType, String entityId) {}

    @SuppressWarnings("unchecked")
    StepExecutionOutcome executeSingleStep(PlanStepDto step, Map<String, String> runtimeVars) throws Exception {
        agentPermissionService.assertStepPermission(step);
        String actionType = step.getActionType() != null ? step.getActionType().trim().toUpperCase() : "";
        Map<String, Object> rawParams = step.getParameters() != null ? step.getParameters() : Map.of();
        String resolvedJson = targetResolver.resolveVariablesInJson(objectMapper.writeValueAsString(rawParams), runtimeVars);
        Map<String, Object> params = objectMapper.readValue(resolvedJson, new TypeReference<Map<String, Object>>() {});

        return switch (actionType) {
            case "CREATE_NAMESPACE" -> {
                CreateNamespaceRequest req = targetResolver.convertCleanParams(params, CreateNamespaceRequest.class);
                NamespaceResponse res = namespaceService.create(req);
                runtimeVars.put("$LAST_NAMESPACE_ID", res.getId());
                yield new StepExecutionOutcome(
                        "Created namespace '" + res.getName() + "' (ID: " + res.getId() + ")",
                        "NAMESPACE", res.getId());
            }
            case "DELETE_NAMESPACE" -> {
                String nsId = targetResolver.resolveTargetId(params, "namespaceId", runtimeVars, "$LAST_NAMESPACE_ID");
                namespaceService.delete(nsId);
                yield new StepExecutionOutcome(
                        "Deleted namespace (ID: " + nsId + ")",
                        "NAMESPACE", nsId);
            }
            case "CREATE_CONNECTION" -> {
                CreateConnectionRequest req = targetResolver.convertCleanParams(params, CreateConnectionRequest.class);
                ConnectionResponse res = connectionService.create(req);
                runtimeVars.put("$LAST_CONNECTION_ID", res.getId());
                runtimeVars.put("$CONNECTION_" + res.getName().toUpperCase().replaceAll("[^A-Z0-9]", "_"), res.getId());
                yield new StepExecutionOutcome(
                        "Created connection '" + res.getName() + "' (" + res.getDbType() + ", ID: " + res.getId() + ")",
                        "CONNECTION", res.getId());
            }
            case "UPDATE_CONNECTION" -> {
                String connId = targetResolver.resolveConnectionId(params, runtimeVars);
                UpdateConnectionRequest req = targetResolver.convertCleanParams(params, UpdateConnectionRequest.class);
                ConnectionResponse res = connectionService.update(connId, req);
                yield new StepExecutionOutcome(
                        "Updated connection '" + res.getName() + "' (ID: " + res.getId() + ")",
                        "CONNECTION", res.getId());
            }
            case "DELETE_CONNECTION" -> {
                String connId = targetResolver.resolveConnectionId(params, runtimeVars);
                connectionService.delete(connId);
                yield new StepExecutionOutcome(
                        "Deleted connection (ID: " + connId + ")",
                        "CONNECTION", connId);
            }
            case "CREATE_PIPELINE" -> {
                CreatePipelineRequest req = targetResolver.convertCleanParams(params, CreatePipelineRequest.class);
                PipelineResponse res = pipelineService.create(req);
                runtimeVars.put("$LAST_PIPELINE_ID", res.getId());
                runtimeVars.put("$PIPELINE_" + res.getName().toUpperCase().replaceAll("[^A-Z0-9]", "_"), res.getId());
                yield new StepExecutionOutcome(
                        "Created pipeline '" + res.getName() + "' (ID: " + res.getId() + ") with " + (res.getTables() != null ? res.getTables().size() : 0) + " table(s)",
                        "PIPELINE", res.getId());
            }
            case "IMPORT_PIPELINE" -> {
                PipelineExportDto exportDto = targetResolver.convertCleanParams(params, PipelineExportDto.class);
                PipelineImportResultDto res = pipelineService.importPipeline(exportDto);
                if (!res.isSuccess()) {
                    throw new DatashifterException("Import failed: " + String.join("; ", res.getErrors()));
                }
                runtimeVars.put("$LAST_PIPELINE_ID", res.getPipelineId());
                if (res.getPipelineName() != null) {
                    runtimeVars.put("$PIPELINE_" + res.getPipelineName().toUpperCase().replaceAll("[^A-Z0-9]", "_"), res.getPipelineId());
                }
                yield new StepExecutionOutcome(
                        "Generated pipeline '" + res.getPipelineName() + "' (ID: " + res.getPipelineId() + ") with "
                                + res.getTablesCount() + " table(s) and " + res.getColumnMappingsCount() + " column mapping(s)",
                        "PIPELINE", res.getPipelineId());
            }
            case "UPDATE_PIPELINE_SETTINGS", "UPDATE_PIPELINE", "RENAME_PIPELINE" -> {
                String pipelineId = targetResolver.resolvePipelineId(params, runtimeVars);
                UpdatePipelineRequest req = targetResolver.convertCleanParams(params, UpdatePipelineRequest.class);
                if (params.containsKey("newName") && (req.getName() == null || req.getName().isBlank())) {
                    req.setName(String.valueOf(params.get("newName")));
                }
                PipelineResponse res = pipelineService.update(pipelineId, req);
                yield new StepExecutionOutcome(
                        "Updated pipeline '" + res.getName() + "' (ID: " + res.getId() + ")",
                        "PIPELINE", res.getId());
            }
            case "DELETE_PIPELINE" -> {
                String pipelineId = targetResolver.resolvePipelineId(params, runtimeVars);
                pipelineService.delete(pipelineId);
                yield new StepExecutionOutcome(
                        "Deleted pipeline (ID: " + pipelineId + ")",
                        "PIPELINE", pipelineId);
            }
            case "ADD_TABLE_PAIR" -> {
                String pipelineId = targetResolver.resolvePipelineId(params, runtimeVars);
                AddTablePairRequest req = targetResolver.convertCleanParams(params, AddTablePairRequest.class);
                PipelineResponse res = pipelineService.addTablePair(pipelineId, req);
                yield new StepExecutionOutcome(
                        "Added table pair " + req.getSourceTable() + " → " + req.getTargetTable() + " to pipeline '" + res.getName() + "'",
                        "PIPELINE", res.getId());
            }
            case "REMOVE_TABLE_PAIR" -> {
                String pipelineId = targetResolver.resolvePipelineId(params, runtimeVars);
                String pipelineTableId = String.valueOf(params.getOrDefault("pipelineTableId", params.get("tableId")));
                PipelineResponse res = pipelineService.removeTablePair(pipelineId, pipelineTableId);
                yield new StepExecutionOutcome(
                        "Removed table pair " + pipelineTableId + " from pipeline '" + res.getName() + "'",
                        "PIPELINE", res.getId());
            }
            case "UPDATE_MAPPINGS" -> {
                String pipelineId = targetResolver.resolvePipelineId(params, runtimeVars);
                Object tablesRaw = params.get("tables");
                List<PipelineTableRequest> tables = objectMapper.convertValue(
                        tablesRaw, new TypeReference<List<PipelineTableRequest>>() {});
                PipelineResponse res = pipelineService.updateMappings(pipelineId, tables);
                yield new StepExecutionOutcome(
                        "Updated column mappings, transformations, and filters for pipeline '" + res.getName() + "' (" + (tables != null ? tables.size() : 0) + " table(s))",
                        "PIPELINE", res.getId());
            }
            case "VALIDATE_PIPELINE" -> {
                String pipelineId = targetResolver.resolvePipelineId(params, runtimeVars);
                PipelineActionRequest actionReq = new PipelineActionRequest();
                actionReq.setAction(PipelineAction.VALIDATE);
                PipelineResponse res = pipelineService.performAction(pipelineId, actionReq);
                if (res.getStatus() == PipelineStatus.INVALID) {
                    yield new StepExecutionOutcome(
                            "Validated pipeline '" + res.getName() + "' — status is INVALID: " + String.join("; ", res.getValidationErrors()),
                            "PIPELINE", res.getId());
                }
                yield new StepExecutionOutcome(
                        "Validated pipeline '" + res.getName() + "' — status is VALIDATED",
                        "PIPELINE", res.getId());
            }
            case "PIPELINE_ACTION", "RUN_PIPELINE" -> {
                String pipelineId = targetResolver.resolvePipelineId(params, runtimeVars);
                String actStr = String.valueOf(params.getOrDefault("action", "START")).toUpperCase();
                PipelineActionRequest actionReq = new PipelineActionRequest();
                actionReq.setAction(PipelineAction.valueOf(actStr));
                PipelineResponse res = pipelineService.performAction(pipelineId, actionReq);
                yield new StepExecutionOutcome(
                        "Executed action " + actStr + " on pipeline '" + res.getName() + "' (status: " + res.getStatus() + ")",
                        "PIPELINE", res.getId());
            }
            case "CREATE_WORKFLOW" -> {
                CreateWorkflowRequest req = targetResolver.convertCleanParams(params, CreateWorkflowRequest.class);
                WorkflowResponse res = workflowService.create(req);
                runtimeVars.put("$LAST_WORKFLOW_ID", res.getId());
                yield new StepExecutionOutcome(
                        "Created workflow '" + res.getName() + "' (ID: " + res.getId() + ") with "
                                + (res.getNodes() != null ? res.getNodes().size() : 0) + " node(s)",
                        "WORKFLOW", res.getId());
            }
            case "UPDATE_WORKFLOW", "RENAME_WORKFLOW" -> {
                String workflowId = targetResolver.resolveWorkflowId(params, runtimeVars);
                UpdateWorkflowRequest req = targetResolver.convertCleanParams(params, UpdateWorkflowRequest.class);
                if (params.containsKey("newName") && (req.getName() == null || req.getName().isBlank())) {
                    req.setName(String.valueOf(params.get("newName")));
                }
                WorkflowResponse res = workflowService.update(workflowId, req);
                yield new StepExecutionOutcome(
                        "Updated workflow '" + res.getName() + "' (ID: " + res.getId() + ", status: " + res.getStatus() + ")",
                        "WORKFLOW", res.getId());
            }
            case "UPDATE_WORKFLOW_CANVAS" -> {
                String workflowId = targetResolver.resolveWorkflowId(params, runtimeVars);
                SaveWorkflowCanvasRequest req = targetResolver.convertCleanParams(params, SaveWorkflowCanvasRequest.class);
                WorkflowResponse res = workflowService.saveCanvas(workflowId, req);
                yield new StepExecutionOutcome(
                        "Updated DAG canvas for workflow '" + res.getName() + "' (status: " + res.getStatus() + ")",
                        "WORKFLOW", res.getId());
            }
            case "ADD_WORKFLOW_PIPELINES" -> {
                String workflowId = targetResolver.resolveWorkflowId(params, runtimeVars);
                AddWorkflowPipelinesRequest req = targetResolver.convertCleanParams(params, AddWorkflowPipelinesRequest.class);
                WorkflowResponse res = workflowService.addPipelines(workflowId, req);
                yield new StepExecutionOutcome(
                        "Added pipelines to workflow '" + res.getName() + "' (total nodes: " + (res.getNodes() != null ? res.getNodes().size() : 0) + ")",
                        "WORKFLOW", res.getId());
            }
            case "REMOVE_WORKFLOW_PIPELINE" -> {
                String workflowId = targetResolver.resolveWorkflowId(params, runtimeVars);
                String pipelineId = targetResolver.resolvePipelineId(params, runtimeVars);
                WorkflowResponse res = workflowService.removePipeline(workflowId, pipelineId);
                yield new StepExecutionOutcome(
                        "Removed pipeline " + pipelineId + " from workflow '" + res.getName() + "'",
                        "WORKFLOW", res.getId());
            }
            case "DELETE_WORKFLOW" -> {
                String workflowId = targetResolver.resolveWorkflowId(params, runtimeVars);
                workflowService.delete(workflowId);
                yield new StepExecutionOutcome(
                        "Deleted workflow (ID: " + workflowId + ")",
                        "WORKFLOW", workflowId);
            }
            case "WORKFLOW_ACTION", "RUN_WORKFLOW" -> {
                String workflowId = targetResolver.resolveWorkflowId(params, runtimeVars);
                String actStr = String.valueOf(params.getOrDefault("action", "START")).toUpperCase();
                WorkflowActionRequest req = WorkflowActionRequest.builder()
                        .action(WorkflowAction.valueOf(actStr))
                        .build();
                WorkflowResponse res = workflowService.performAction(workflowId, req);
                yield new StepExecutionOutcome(
                        "Executed action " + actStr + " on workflow '" + res.getName() + "' (status: " + res.getStatus() + ")",
                        "WORKFLOW", res.getId());
            }
            case "DELETE_UDF" -> {
                String udfId = targetResolver.resolveUdfId(params);
                udfRegistryService.delete(udfId);
                yield new StepExecutionOutcome(
                        "Deleted UDF (ID: " + udfId + ")",
                        "UDF", udfId);
            }
            case "CLEAR_ERRORS" -> {
                String pipelineId = targetResolver.resolvePipelineId(params, runtimeVars);
                monitorService.clearErrors(pipelineId);
                yield new StepExecutionOutcome(
                        "Cleared error logs for pipeline " + pipelineId,
                        "PIPELINE", pipelineId);
            }
            default -> throw new DatashifterException("Unsupported plan step actionType: " + actionType);
        };
    }
}
