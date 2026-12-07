package com.datashifter.ai.services;

import com.datashifter.common.dtos.ConnectionDtos.ConnectionResponse;
import com.datashifter.common.dtos.PipelineDtos.PipelineSummaryResponse;
import com.datashifter.common.dtos.UdfDtos.UdfResponse;
import com.datashifter.common.dtos.WorkflowDtos.WorkflowSummaryResponse;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.connector.services.interfaces.ConnectionService;
import com.datashifter.pipeline.services.interfaces.PipelineService;
import com.datashifter.pipeline.services.interfaces.WorkflowService;
import com.datashifter.udf.services.UdfRegistryService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Resolves entity IDs (workflow, pipeline, connection, UDF) and runtime variables for Beetel plan steps.
 */
@Component
@RequiredArgsConstructor
class BeetelTargetResolver {

    private final ConnectionService connectionService;
    private final PipelineService pipelineService;
    private final WorkflowService workflowService;
    private final UdfRegistryService udfRegistryService;
    private final ObjectMapper objectMapper;

    <T> T convertCleanParams(Map<String, Object> params, Class<T> targetClass) {
        Map<String, Object> copy = new HashMap<>(params);
        copy.remove("workflowId");
        copy.remove("pipelineId");
        copy.remove("connectionId");
        copy.remove("udfId");
        copy.remove("id");
        copy.remove("newName");
        return objectMapper.convertValue(copy, targetClass);
    }

    String resolveWorkflowId(Map<String, Object> params, Map<String, String> runtimeVars) {
        try {
            String candidate = resolveTargetId(params, "workflowId", runtimeVars, "$LAST_WORKFLOW_ID");
            for (WorkflowSummaryResponse w : workflowService.getAll()) {
                if (w.getId().equals(candidate) || (w.getName() != null && w.getName().equalsIgnoreCase(candidate))) {
                    return w.getId();
                }
            }
            return candidate;
        } catch (Exception ignored) {
            Object byName = params.getOrDefault("workflowName", params.get("currentName"));
            if (byName != null) {
                String nameStr = String.valueOf(byName).trim();
                for (WorkflowSummaryResponse w : workflowService.getAll()) {
                    if (w.getName() != null && w.getName().equalsIgnoreCase(nameStr)) {
                        return w.getId();
                    }
                }
            }
            List<WorkflowSummaryResponse> all = workflowService.getAll();
            if (all.size() == 1) {
                return all.get(0).getId();
            }
            throw new DatashifterException("Missing required workflowId for plan step");
        }
    }

    String resolvePipelineId(Map<String, Object> params, Map<String, String> runtimeVars) {
        try {
            String candidate = resolveTargetId(params, "pipelineId", runtimeVars, "$LAST_PIPELINE_ID");
            for (PipelineSummaryResponse p : pipelineService.getAll()) {
                if (p.getId().equals(candidate) || (p.getName() != null && p.getName().equalsIgnoreCase(candidate))) {
                    return p.getId();
                }
            }
            return candidate;
        } catch (Exception ignored) {
            Object byName = params.getOrDefault("pipelineName", params.get("currentName"));
            if (byName != null) {
                String nameStr = String.valueOf(byName).trim();
                for (PipelineSummaryResponse p : pipelineService.getAll()) {
                    if (p.getName() != null && p.getName().equalsIgnoreCase(nameStr)) {
                        return p.getId();
                    }
                }
            }
            throw new DatashifterException("Missing required pipelineId for plan step");
        }
    }

    String resolveConnectionId(Map<String, Object> params, Map<String, String> runtimeVars) {
        try {
            String candidate = resolveTargetId(params, "connectionId", runtimeVars, "$LAST_CONNECTION_ID");
            for (ConnectionResponse c : connectionService.getAll()) {
                if (c.getId().equals(candidate) || (c.getName() != null && c.getName().equalsIgnoreCase(candidate))) {
                    return c.getId();
                }
            }
            return candidate;
        } catch (Exception ignored) {
            Object byName = params.getOrDefault("connectionName", params.get("name"));
            if (byName != null) {
                String nameStr = String.valueOf(byName).trim();
                for (ConnectionResponse c : connectionService.getAll()) {
                    if (c.getName() != null && c.getName().equalsIgnoreCase(nameStr)) {
                        return c.getId();
                    }
                }
            }
            throw new DatashifterException("Missing required connectionId for plan step");
        }
    }

    String resolveUdfId(Map<String, Object> params) {
        Object raw = params.getOrDefault("udfId",
                params.getOrDefault("id",
                        params.getOrDefault("udfName", params.get("name"))));
        List<UdfResponse> allUdfs = udfRegistryService.getAll();
        if (raw != null && !String.valueOf(raw).isBlank()) {
            String target = String.valueOf(raw).trim();
            for (UdfResponse u : allUdfs) {
                if (target.equals(u.getId())
                        || (u.getName() != null && u.getName().equalsIgnoreCase(target))
                        || (u.getArtifactName() != null && (u.getArtifactName().equalsIgnoreCase(target)
                            || u.getArtifactName().toLowerCase().startsWith(target.toLowerCase())))) {
                    return u.getId();
                }
            }
            return target;
        }
        if (allUdfs.size() == 1) {
            return allUdfs.get(0).getId();
        }
        throw new DatashifterException("Missing required udfId or udfName for DELETE_UDF step");
    }

    String resolveTargetId(Map<String, Object> params, String key, Map<String, String> runtimeVars, String fallbackVar) {
        Object val = params.getOrDefault(key, params.get("id"));
        if (val != null && !String.valueOf(val).isBlank() && !String.valueOf(val).startsWith("$")) {
            return String.valueOf(val);
        }
        if (val != null && runtimeVars.containsKey(String.valueOf(val))) {
            return runtimeVars.get(String.valueOf(val));
        }
        String fallback = runtimeVars.get(fallbackVar);
        if (fallback != null && !fallback.isBlank()) {
            return fallback;
        }
        throw new DatashifterException("Missing required target ID (" + key + ") for plan step");
    }

    String resolveVariablesInJson(String json, Map<String, String> runtimeVars) {
        String result = json;
        for (Map.Entry<String, String> entry : runtimeVars.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                result = result.replace(entry.getKey(), entry.getValue());
            }
        }
        return result;
    }
}
