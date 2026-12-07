package com.datashifter.ai.services;

import com.datashifter.ai.services.BeetelPromptBuilder.PlanExtractionResult;
import com.datashifter.ai.services.BeetelToolExecutor.StepExecutionOutcome;
import com.datashifter.ai.services.LlmClientRouter.LlmInvocationResult;
import com.datashifter.ai.spi.BeetelCapability;
import com.datashifter.ai.tools.BeetelActionToolFacade;
import com.datashifter.ai.tools.BeetelReadOnlyToolFacade;
import com.datashifter.common.dtos.AiDtos.*;
import com.datashifter.common.enums.*;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.exceptions.ResourceNotFoundException;
import com.datashifter.common.models.AiChatMessage;
import com.datashifter.common.models.AiChatSession;
import com.datashifter.common.models.AiExecutionPlan;
import com.datashifter.common.repositories.AiChatMessageRepository;
import com.datashifter.common.repositories.AiChatSessionRepository;
import com.datashifter.common.repositories.AiExecutionPlanRepository;
import com.datashifter.common.security.UserContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class BeetelAgentService {

    private final AiChatSessionRepository sessionRepository;
    private final AiChatMessageRepository messageRepository;
    private final AiExecutionPlanRepository planRepository;
    private final LlmClientRouter llmClientRouter;
    private final BeetelReadOnlyToolFacade readOnlyToolFacade;
    private final BeetelActionToolFacade actionToolFacade;
    private final List<BeetelCapability> capabilities;
    private final BeetelSessionManager sessionManager;
    private final BeetelPromptBuilder promptBuilder;
    private final BeetelToolExecutor toolExecutor;
    private final BeetelSessionHelper sessionHelper;

    @Value("${datashifter.ai.agent-name:Beetel}")
    private String agentName;

    @Transactional(readOnly = true)
    public List<ChatParticipantDto> listOrganizationMembers() { return listOrganizationMembers(null, null); }

    @Transactional(readOnly = true)
    public List<ChatParticipantDto> listOrganizationMembers(String search, Integer limit) { return sessionManager.listOrganizationMembers(search, limit); }

    @Transactional(readOnly = true)
    public List<ChatSessionResponse> listSessions(AiContextType contextType, String contextId) { return sessionManager.listSessions(contextType, contextId); }
    @Transactional
    public ChatSessionResponse createSession(CreateChatSessionRequest request) { return sessionManager.createSession(request); }
    @Transactional(readOnly = true)
    public ChatSessionResponse getSession(String sessionId) { return getSession(sessionId, BeetelSessionHelper.DEFAULT_MESSAGE_PAGE_SIZE); }
    @Transactional(readOnly = true)
    public ChatSessionResponse getSession(String sessionId, Integer limit) { return sessionManager.getSession(sessionId, limit); }
    @Transactional(readOnly = true)
    public ChatMessagePageResponse getSessionMessagesPage(String sessionId, String beforeMessageId, Integer limit) { return sessionManager.getSessionMessagesPage(sessionId, beforeMessageId, limit); }
    @Transactional
    public ChatSessionResponse shareSession(String sessionId, ShareChatSessionRequest request) { return sessionManager.shareSession(sessionId, request); }
    @Transactional
    public ChatSessionResponse updateSessionContext(String sessionId, UpdateSessionContextRequest request) { return sessionManager.updateSessionContext(sessionId, request); }
    @Transactional
    public void deleteSession(String sessionId) { sessionManager.deleteSession(sessionId); }
    // =========================================================================
    // CHAT & PLAN GENERATION
    // =========================================================================
    public ChatMessageResponse sendMessage(ChatMessageRequest request) {
        if ((request.getMessage() == null || request.getMessage().isBlank())
                && (request.getMarkdownContent() == null || request.getMarkdownContent().isBlank())) {
            throw new DatashifterException("Message or markdown specification is required.");
        }
        String currentUserId = UserContext.getCurrentUserId();
        String currentOrgId = UserContext.getCurrentOrgId();

        AiChatSession session;
        if (request.getSessionId() != null && !request.getSessionId().isBlank()) {
            session = sessionHelper.findAuthorizedSession(request.getSessionId());
            if (request.getContextType() != null) {
                session.setContextType(request.getContextType());
                session.setContextId(request.getContextId());
                session.setContextName(request.getContextName());
            }
        } else {
            session = AiChatSession.builder()
                    .userId(currentUserId)
                    .orgId(currentOrgId)
                    .title(promptBuilder.deriveSessionTitle(request.getMessage(), request.getMarkdownFileName()))
                    .contextType(request.getContextType() != null ? request.getContextType() : AiContextType.NONE)
                    .contextId(request.getContextId())
                    .contextName(request.getContextName())
                    .build();
            session = sessionRepository.save(session);
        }

        // Auto-title session if still default
        if (("New " + agentName + " Chat").equals(session.getTitle()) || "New Beetel Chat".equals(session.getTitle())) {
            session.setTitle(promptBuilder.deriveSessionTitle(request.getMessage(), request.getMarkdownFileName()));
        }

        List<AiChatMessage> existingMessages = new ArrayList<>(
                messageRepository.findLatestMessages(session.getId(), PageRequest.of(0, 6))
        );
        Collections.reverse(existingMessages);

        String userPromptText = promptBuilder.buildUserPromptWithMarkdown(request);

        // Save user message with sender identity
        AiChatMessage userMsg = AiChatMessage.builder()
                .sessionId(session.getId())
                .senderUserId(currentUserId)
                .role("USER")
                .content(request.getMessage() != null && !request.getMessage().isBlank()
                        ? request.getMessage().trim()
                        : "Uploaded markdown requirement file: `" + request.getMarkdownFileName() + "`")
                .markdownFileName(request.getMarkdownFileName())
                .markdownContent(request.getMarkdownContent())
                .build();
        messageRepository.save(userMsg);

        // Build conversation history for LLM (last 6 USER/ASSISTANT messages, capped to prevent token bloat)
        List<Message> historyForLlm = new ArrayList<>();
        int startIdx = Math.max(0, existingMessages.size() - 6);
        for (int i = startIdx; i < existingMessages.size(); i++) {
            AiChatMessage m = existingMessages.get(i);
            String msgContent = m.getContent() != null ? m.getContent() : "";
            if (msgContent.length() > 1200) {
                msgContent = msgContent.substring(0, 1200) + "... [truncated]";
            }
            if ("USER".equalsIgnoreCase(m.getRole())) {
                historyForLlm.add(new UserMessage(msgContent));
            } else if ("ASSISTANT".equalsIgnoreCase(m.getRole())) {
                historyForLlm.add(new AssistantMessage(msgContent));
            }
        }

        // Build System Prompt with extensible advisors and capabilities
        String systemPrompt = promptBuilder.buildSystemPrompt(userPromptText, session.getContextType(), session.getContextId());

        // Collect all tool beans: read-only discovery, mutating action facade, and extensible capabilities
        List<Object> toolBeans = new ArrayList<>();
        toolBeans.add(readOnlyToolFacade);
        toolBeans.add(actionToolFacade);
        for (BeetelCapability cap : capabilities) {
            if (cap.isEnabled() && cap.getToolBeans() != null) {
                toolBeans.addAll(cap.getToolBeans());
            }
        }

        LlmInvocationResult llmResult;
        try {
            llmResult = llmClientRouter.callWithFailover(
                    systemPrompt,
                    historyForLlm,
                    userPromptText,
                    toolBeans,
                    request.getPreferredProvider(),
                    session.getUserId()
            );
        } catch (Exception ex) {
            String errorText = ex.getMessage() != null && !ex.getMessage().isBlank()
                    ? ex.getMessage()
                    : "Beetel encountered an unexpected error while invoking configured LLM providers.";
            log.warn("Persisting LLM error message in session {}: {}", session.getId(), errorText);

            AiChatMessage errorMsg = AiChatMessage.builder()
                    .sessionId(session.getId())
                    .role("ERROR")
                    .content(errorText)
                    .providerUsed(request.getPreferredProvider() != null ? request.getPreferredProvider().name() : "AUTO_FAILOVER")
                    .build();
            errorMsg = messageRepository.save(errorMsg);

            session.setUpdatedAt(Instant.now());
            sessionRepository.save(session);

            return sessionHelper.toMessageResponse(errorMsg, Map.of());
        }

        String rawContent = llmResult.content();
        PlanExtractionResult extraction = promptBuilder.extractAndSavePlanIfPresent(rawContent, session);
        AiExecutionPlan savedPlan = extraction.plan();
        String cleanAssistantText;
        if (extraction.restrictionMessage() != null) {
            cleanAssistantText = extraction.restrictionMessage();
        } else {
            cleanAssistantText = promptBuilder.stripPlanBlock(rawContent).trim();
            if (cleanAssistantText.isEmpty() && savedPlan != null) {
                cleanAssistantText = "I have prepared an execution plan **" + savedPlan.getTitle() + "**. Please review the summary and steps below, and click **Approve & Execute** to proceed.";
            }
        }

        AiChatMessage assistantMsg = AiChatMessage.builder()
                .sessionId(session.getId())
                .role("ASSISTANT")
                .content(cleanAssistantText)
                .planId(savedPlan != null ? savedPlan.getId() : null)
                .providerUsed(llmResult.providerUsed())
                .modelUsed(llmResult.modelUsed())
                .keySource(llmResult.keySource())
                .build();
        assistantMsg = messageRepository.save(assistantMsg);

        session.setUpdatedAt(Instant.now());
        sessionRepository.save(session);

        return sessionHelper.toMessageResponse(assistantMsg, savedPlan != null ? Map.of(savedPlan.getId(), savedPlan) : Map.of());
    }

    // =========================================================================
    // PLAN CONFIRMATION & EXECUTION
    // =========================================================================

    public ChatMessageResponse decidePlan(String planId, PlanDecisionRequest decision) {
        String orgId = UserContext.getCurrentOrgId();
        AiExecutionPlan plan = planRepository.findByIdAndOrgId(planId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("AiExecutionPlan", planId));

        AiChatSession session = sessionHelper.findAuthorizedSession(plan.getSessionId());

        if (plan.getStatus() != AiPlanStatus.PENDING_CONFIRMATION && plan.getStatus() != AiPlanStatus.FAILED) {
            throw new DatashifterException("Plan is already in status: " + plan.getStatus());
        }

        if (!decision.isApproved()) {
            plan.setStatus(AiPlanStatus.REJECTED);
            plan.setCompletedAt(Instant.now());
            plan = planRepository.save(plan);

            String feedbackNote = decision.getFeedback() != null && !decision.getFeedback().isBlank()
                    ? " Reason/feedback: _" + decision.getFeedback().trim() + "_. Let me know how you'd like to adjust the plan!"
                    : " Let me know what changes you'd like to make to the plan.";

            AiChatMessage rejectedMsg = AiChatMessage.builder()
                    .sessionId(session.getId())
                    .role("ASSISTANT")
                    .content("Execution plan **" + plan.getTitle() + "** was cancelled." + feedbackNote)
                    .planId(plan.getId())
                    .build();
            rejectedMsg = messageRepository.save(rejectedMsg);
            return sessionHelper.toMessageResponse(rejectedMsg, Map.of(plan.getId(), plan));
        }

        // Execute approved plan steps sequentially
        plan.setStatus(AiPlanStatus.EXECUTING);
        plan.setConfirmedAt(Instant.now());
        planRepository.save(plan);

        List<PlanStepDto> steps = sessionHelper.parseStepsJson(plan.getStepsJson());
        List<String> executionLogs = new ArrayList<>();
        Map<String, String> runtimeVars = new HashMap<>();
        if (session.getContextType() == AiContextType.PIPELINE && session.getContextId() != null) {
            runtimeVars.put("$CONTEXT_PIPELINE_ID", session.getContextId());
            runtimeVars.put("$LAST_PIPELINE_ID", session.getContextId());
        } else if (session.getContextType() == AiContextType.WORKFLOW && session.getContextId() != null) {
            runtimeVars.put("$CONTEXT_WORKFLOW_ID", session.getContextId());
            runtimeVars.put("$LAST_WORKFLOW_ID", session.getContextId());
        }

        boolean allSucceeded = true;
        String primaryEntityType = null;
        String primaryEntityId = null;

        for (PlanStepDto step : steps) {
            try {
                StepExecutionOutcome outcome = toolExecutor.executeSingleStep(step, runtimeVars);
                step.setStatus("COMPLETED");
                step.setResultSummary(outcome.summary());
                executionLogs.add("Step " + step.getStepNumber() + " (" + step.getTitle() + "): " + outcome.summary());
                if (outcome.entityType() != null && outcome.entityId() != null) {
                    primaryEntityType = outcome.entityType();
                    primaryEntityId = outcome.entityId();
                }
            } catch (Exception ex) {
                allSucceeded = false;
                String err = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
                step.setStatus("FAILED");
                step.setResultSummary("Failed: " + err);
                executionLogs.add("Step " + step.getStepNumber() + " (" + step.getTitle() + ") FAILED: " + err);
                log.error("Beetel plan {} failed at step {}: {}", planId, step.getStepNumber(), err, ex);
                break;
            }
        }

        // Mark remaining steps as SKIPPED if an earlier step failed
        if (!allSucceeded) {
            for (PlanStepDto step : steps) {
                if ("PENDING".equals(step.getStatus()) || step.getStatus() == null) {
                    step.setStatus("SKIPPED");
                }
            }
        }

        plan.setStepsJson(sessionHelper.toJson(steps));
        plan.setExecutionLogJson(sessionHelper.toJson(executionLogs));
        plan.setResultEntityType(primaryEntityType);
        plan.setResultEntityId(primaryEntityId);
        plan.setStatus(allSucceeded ? AiPlanStatus.COMPLETED : AiPlanStatus.FAILED);
        plan.setCompletedAt(Instant.now());
        plan = planRepository.save(plan);

        // If a new pipeline or workflow was created and session had no context, bind it!
        if (allSucceeded && primaryEntityId != null && session.getContextType() == AiContextType.NONE) {
            if ("PIPELINE".equals(primaryEntityType)) {
                session.setContextType(AiContextType.PIPELINE);
                session.setContextId(primaryEntityId);
                sessionRepository.save(session);
            } else if ("WORKFLOW".equals(primaryEntityType)) {
                session.setContextType(AiContextType.WORKFLOW);
                session.setContextId(primaryEntityId);
                sessionRepository.save(session);
            }
        }

        StringBuilder summaryMd = new StringBuilder();
        if (allSucceeded) {
            summaryMd.append("✅ **Plan Executed Successfully: ").append(plan.getTitle()).append("**\n\n");
        } else {
            summaryMd.append("⚠️ **Plan Execution Encountered an Error: ").append(plan.getTitle()).append("**\n\n");
        }
        for (String logEntry : executionLogs) {
            summaryMd.append("- ").append(logEntry).append("\n");
        }

        AiChatMessage resultMsg = AiChatMessage.builder()
                .sessionId(session.getId())
                .role("ASSISTANT")
                .content(summaryMd.toString())
                .planId(plan.getId())
                .build();
        resultMsg = messageRepository.save(resultMsg);

        return sessionHelper.toMessageResponse(resultMsg, Map.of(plan.getId(), plan));
    }
}
