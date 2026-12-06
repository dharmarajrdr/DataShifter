package com.datashifter.ai.services;

import com.datashifter.ai.spi.BeetelCapability;
import com.datashifter.ai.spi.BeetelContextAdvisor;
import com.datashifter.common.dtos.AiDtos.ChatMessageRequest;
import com.datashifter.common.dtos.AiDtos.PlanStepDto;
import com.datashifter.common.enums.AiContextType;
import com.datashifter.common.enums.AiPlanStatus;
import com.datashifter.common.models.AiChatSession;
import com.datashifter.common.models.AiExecutionPlan;
import com.datashifter.common.repositories.AiExecutionPlanRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds system/user prompts for Beetel and extracts structured execution plans from LLM responses.
 */
@Component
@RequiredArgsConstructor
@Slf4j
class BeetelPromptBuilder {

    private static final Pattern PLAN_BLOCK_PATTERN = Pattern.compile(
            "<BEETEL_PLAN>\\s*(\\{.*?})\\s*</BEETEL_PLAN>",
            Pattern.DOTALL
    );

    private final AgentPermissionService agentPermissionService;
    private final List<BeetelCapability> capabilities;
    private final List<BeetelContextAdvisor> contextAdvisors;
    private final AiExecutionPlanRepository planRepository;
    private final ObjectMapper objectMapper;

    @Value("${datashifter.ai.agent-name:Beetel}")
    private String agentName;

    record PlanExtractionResult(AiExecutionPlan plan, String restrictionMessage) {}

    String buildSystemPrompt(String userMessage, AiContextType contextType, String contextId) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are **").append(agentName).append("**, DataShifter's intelligent Agentic AI Data Engineering Assistant.\n");
        sb.append("Your mission is to help users design, generate, validate, orchestrate, and debug database migration pipelines, DAG workflows, connections, and UDFs.\n\n");

        sb.append("""
                ### Core Operating Rules
                1. **Use Pre-Loaded Live Workspace Inventory First**:
                   - The current Connections, Pipelines, Workflows (with full DAG nodes & edges), UDFs, and Installed Adapters are already listed below under **Live Workspace Inventory** and **Installed Adapters & Connectors**. Do NOT call list tools unless the inventory is missing.
                   - Only call `listDatabaseTables` or `getTableSchema` when you need table/column schemas for a specific `connectionId`, or `getPipelineErrorLogs` / `getPipelineDetails` when debugging a specific pipeline.
                2. **Never Guess Missing Details (Ask First!)**:
                   - When generating a pipeline or workflow (from chat or a `.md` specification), verify that the source connection, target connection, and table names exist.
                   - If a connection does not exist and credentials (`dbType`, `host`, `port`, `databaseName`, `username`, `password`) are missing, or if table names are missing, **DO NOT generate a plan yet** — politely ask the user for the missing details.
                3. **Plan-Confirm-Execute Protocol (Mandatory for All Mutations)**:
                   - Never claim a pipeline, workflow, connection, or UDF has already been created/updated/deleted before user confirmation.
                   - Whenever the user asks to create, update, rename, delete, validate, or run any pipeline, workflow, connection, namespace, or UDF, summarize the plan and steps in markdown AND append a `<BEETEL_PLAN>` JSON block at the end of your message:
                   <BEETEL_PLAN>
                   {
                     "title": "Plan title",
                     "summary": "Brief summary of the plan",
                     "steps": [
                       {
                         "stepNumber": 1,
                         "actionType": "UPDATE_WORKFLOW",
                         "title": "Rename workflow to Stg Workflow",
                         "description": "Update workflow name from Dev Workflow to Stg Workflow",
                         "toolName": "WorkflowService.update",
                         "parameters": {
                           "workflowId": "<workflow-id>",
                           "name": "Stg Workflow"
                         }
                       }
                     ]
                   }
                   </BEETEL_PLAN>
                - Supported `actionType` & `parameters`:
                  - `CREATE_NAMESPACE`: `{"name","description","color"}`
                  - `DELETE_NAMESPACE`: `{"namespaceId"}`
                  - `CREATE_CONNECTION`: `{"name","dbType":"POSTGRESQL|MYSQL|ORACLE|SQL_SERVER|SPANNER","host","port","databaseName","schemaName","username","password"}`
                  - `UPDATE_CONNECTION`: `{"connectionId","name","host","port","databaseName","schemaName","username","password"}`
                  - `DELETE_CONNECTION`: `{"connectionId"}`
                  - `CREATE_PIPELINE`: `{"name","description","namespaceId","sourceConnectionId","targetConnectionId","chunkSize":10000,"defaultWriteMode":"UPSERT|INSERT|REPLACE|INSERT_IGNORE","tables":[{"sourceTable","executionOrder":0,"targetMappings":[{"targetTable","writeMode"}]}]}`
                  - `UPDATE_PIPELINE`: `{"pipelineId","name","description","chunkSize","defaultWriteMode","ignoreExceptions","maxErrorThreshold"}` (use this to rename or update pipeline settings)
                  - `DELETE_PIPELINE`: `{"pipelineId"}`
                  - `UPDATE_MAPPINGS`: `{"pipelineId":"$LAST_PIPELINE_ID or <id>","tables":[{"sourceTable","executionOrder":0,"mappingType":"ONE_TO_ONE","targetMappings":[{"targetTable","writeMode":"UPSERT","columnMappings":[{"sourceColumn","sourceType","targetColumn","targetType","mappingOrder":0,"transformations":[{"functionName":"TRIM|UPPER|...","arguments":null,"executionOrder":0}]}]}],"filters":[]}]}`
                  - `ADD_TABLE_PAIR`: `{"pipelineId","sourceTable","targetTable"}`
                  - `REMOVE_TABLE_PAIR`: `{"pipelineId","pipelineTableId"}`
                  - `VALIDATE_PIPELINE`: `{"pipelineId":"$LAST_PIPELINE_ID or <id>"}`
                  - `RUN_PIPELINE`: `{"pipelineId","action":"START|PAUSE|RESUME|STOP"}`
                  - `CREATE_WORKFLOW`: `{"name","description","nodes":[{"pipelineId","positionX":120,"positionY":100}],"edges":[{"sourcePipelineId","targetPipelineId","onFailureAction":"STOP_WORKFLOW"}]}`
                  - `UPDATE_WORKFLOW`: `{"workflowId","name","description","namespaceId"}` (use this to rename or update a workflow's metadata)
                  - `UPDATE_WORKFLOW_CANVAS`: `{"workflowId":"$LAST_WORKFLOW_ID or <id>","nodes":[{"pipelineId","positionX":120,"positionY":100}],"edges":[{"sourcePipelineId","targetPipelineId","onFailureAction":"STOP_WORKFLOW"}]}`
                  - `ADD_WORKFLOW_PIPELINES`: `{"workflowId","pipelineIds":["<pipeline-id>"]}`
                  - `REMOVE_WORKFLOW_PIPELINE`: `{"workflowId","pipelineId"}`
                  - `DELETE_WORKFLOW`: `{"workflowId"}`
                  - `RUN_WORKFLOW`: `{"workflowId","action":"START|PAUSE|RESUME|STOP|RERUN_FAILED_STAGE|RERUN_FROM_CHECKPOINT"}`
                  - `DELETE_UDF`: `{"udfId":"<udf-id>","udfName":"<udf-name>"}` (use this to delete a registered Java UDF)
                  - `CLEAR_ERRORS`: `{"pipelineId"}`
                - Cross-step variables supported: `$LAST_CONNECTION_ID`, `$LAST_PIPELINE_ID`, `$LAST_WORKFLOW_ID`, `$PIPELINE_<UPPERCASE_NAME>`.
                """);

        sb.append(agentPermissionService.buildPolicyPromptSection());

        for (BeetelCapability cap : capabilities) {
            if (cap.isEnabled()) {
                String aug = cap.augmentSystemContext(userMessage,
                        contextType != null ? contextType.name() : null,
                        contextId);
                if (aug != null && !aug.isBlank()) {
                    sb.append("\n").append(aug).append("\n");
                }
            }
        }

        contextAdvisors.stream()
                .sorted(Comparator.comparingInt(BeetelContextAdvisor::getOrder))
                .forEach(advisor -> {
                    String section = advisor.buildContextSection(userMessage, contextType, contextId);
                    if (section != null && !section.isBlank()) {
                        sb.append("\n").append(section).append("\n");
                    }
                });

        return sb.toString();
    }

    String buildUserPromptWithMarkdown(ChatMessageRequest request) {
        StringBuilder sb = new StringBuilder();
        if (request.getMarkdownContent() != null && !request.getMarkdownContent().isBlank()) {
            sb.append("The user attached a Markdown specification file");
            if (request.getMarkdownFileName() != null && !request.getMarkdownFileName().isBlank()) {
                sb.append(" (`").append(request.getMarkdownFileName()).append("`)");
            }
            sb.append(":\n\n```markdown\n")
                    .append(request.getMarkdownContent().trim())
                    .append("\n```\n\n");
            sb.append("Analyze the markdown requirements carefully. Inspect existing connections, tables, and schemas using your tools. If any required connection details, table names, or column mappings are missing, ask the user for them. If all details are available, formulate a complete step-by-step Execution Plan (`<BEETEL_PLAN>`) and ask for user confirmation.\n\n");
        }
        if (request.getMessage() != null && !request.getMessage().isBlank()) {
            sb.append(request.getMessage().trim());
        }
        return sb.toString();
    }

    PlanExtractionResult extractAndSavePlanIfPresent(String rawContent, AiChatSession session) {
        if (rawContent == null || rawContent.isBlank()) {
            return new PlanExtractionResult(null, null);
        }
        Matcher matcher = PLAN_BLOCK_PATTERN.matcher(rawContent);
        if (!matcher.find()) {
            return new PlanExtractionResult(null, null);
        }

        String jsonBlock = matcher.group(1);
        try {
            JsonNode root = objectMapper.readTree(jsonBlock);
            String title = root.path("title").asText("Beetel Execution Plan");
            String summary = root.path("summary").asText("Review and confirm the steps below to execute.");
            JsonNode stepsNode = root.path("steps");

            List<PlanStepDto> steps = new ArrayList<>();
            if (stepsNode.isArray()) {
                int idx = 1;
                for (JsonNode sn : stepsNode) {
                    Map<String, Object> params = sn.has("parameters") && sn.get("parameters").isObject()
                            ? objectMapper.convertValue(sn.get("parameters"), new TypeReference<Map<String, Object>>() {})
                            : Map.of();
                    steps.add(PlanStepDto.builder()
                            .stepNumber(sn.path("stepNumber").asInt(idx))
                            .actionType(sn.path("actionType").asText("UNKNOWN"))
                            .title(sn.path("title").asText("Step " + idx))
                            .description(sn.path("description").asText(""))
                            .toolName(sn.path("toolName").asText(""))
                            .parameters(params)
                            .status("PENDING")
                            .build());
                    idx++;
                }
            }

            if (steps.isEmpty()) {
                return new PlanExtractionResult(null, null);
            }

            Optional<String> restriction = agentPermissionService.validatePlanPermissions(steps);
            if (restriction.isPresent()) {
                return new PlanExtractionResult(null, restriction.get());
            }

            AiExecutionPlan plan = AiExecutionPlan.builder()
                    .sessionId(session.getId())
                    .orgId(session.getOrgId())
                    .userId(session.getUserId())
                    .title(title)
                    .summary(summary)
                    .status(AiPlanStatus.PENDING_CONFIRMATION)
                    .contextType(session.getContextType())
                    .contextId(session.getContextId())
                    .stepsJson(objectMapper.writeValueAsString(steps))
                    .build();

            return new PlanExtractionResult(planRepository.save(plan), null);
        } catch (Exception e) {
            log.warn("Could not parse <BEETEL_PLAN> JSON block from LLM output: {}", e.getMessage());
            return new PlanExtractionResult(null, null);
        }
    }

    String stripPlanBlock(String rawContent) {
        if (rawContent == null) {
            return "";
        }
        return PLAN_BLOCK_PATTERN.matcher(rawContent).replaceAll("");
    }

    String deriveSessionTitle(String message, String markdownFileName) {
        if (markdownFileName != null && !markdownFileName.isBlank()) {
            return "Spec: " + markdownFileName;
        }
        if (message == null || message.isBlank()) {
            return "New " + agentName + " Chat";
        }
        String clean = message.trim().replaceAll("\\s+", " ");
        return clean.length() > 48 ? clean.substring(0, 48) + "..." : clean;
    }
}
