package com.datashifter.ai.services;

import com.datashifter.common.dtos.AiDtos.ChatMessageResponse;
import com.datashifter.common.dtos.AiDtos.ChatParticipantDto;
import com.datashifter.common.dtos.AiDtos.ChatSessionResponse;
import com.datashifter.common.dtos.AiDtos.ExecutionPlanResponse;
import com.datashifter.common.dtos.AiDtos.PlanStepDto;
import com.datashifter.common.models.AiChatMessage;
import com.datashifter.common.models.AiChatSession;
import com.datashifter.common.models.AiChatSessionMember;
import com.datashifter.common.models.AiExecutionPlan;
import com.datashifter.common.models.AppUser;
import com.datashifter.common.repositories.AiChatMessageRepository;
import com.datashifter.common.repositories.AiChatSessionMemberRepository;
import com.datashifter.common.repositories.AiChatSessionRepository;
import com.datashifter.common.repositories.AiExecutionPlanRepository;
import com.datashifter.common.repositories.CommonAppUserRepository;
import com.datashifter.common.security.UserContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Helper for Beetel chat session authorization, DTO mapping, and JSON serialization.
 */
@Component
@RequiredArgsConstructor
class BeetelSessionHelper {

    static final int DEFAULT_MESSAGE_PAGE_SIZE = 15;

    private final AiChatSessionRepository sessionRepository;
    private final AiChatSessionMemberRepository sessionMemberRepository;
    private final AiChatMessageRepository messageRepository;
    private final AiExecutionPlanRepository planRepository;
    private final CommonAppUserRepository appUserRepository;
    private final ObjectMapper objectMapper;

    AiChatSession findAuthorizedSession(String sessionId) {
        String userId = UserContext.getCurrentUserId();
        String orgId = UserContext.getCurrentOrgId();
        AiChatSession session = sessionRepository.findByIdAndOrgId(sessionId, orgId)
                .orElseThrow(() -> new AccessDeniedException(
                        "You don't have permission to access this page. Contact your organization administrator to request the required permissions."));

        boolean isOwner = session.getUserId().equals(userId);
        boolean isSharedMember = !isOwner
                && sessionMemberRepository.existsBySessionIdAndUserIdAndOrgId(sessionId, userId, orgId);

        if (!isOwner && !isSharedMember) {
            throw new AccessDeniedException(
                    "You don't have permission to access this page. Contact your organization administrator to request the required permissions.");
        }
        return session;
    }

    ChatParticipantDto toParticipantDto(AppUser u, boolean isOwner, Instant grantedAt) {
        if (u == null) {
            return null;
        }
        return ChatParticipantDto.builder()
                .userId(u.getId())
                .fullName(u.getFullName())
                .email(u.getAccount() != null ? u.getAccount().getEmail() : null)
                .displayInitials(u.getDisplayInitials() != null && !u.getDisplayInitials().isBlank()
                        ? u.getDisplayInitials()
                        : deriveInitials(u.getFullName()))
                .avatarColor(u.getAvatarColor() != null && !u.getAvatarColor().isBlank()
                        ? u.getAvatarColor()
                        : "#534AB7")
                .roleName(u.getRole() != null ? u.getRole().getName() : "Member")
                .isOwner(isOwner)
                .grantedAt(grantedAt)
                .build();
    }

    String deriveInitials(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "U";
        }
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        }
        return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase();
    }

    ChatSessionResponse toSessionResponse(AiChatSession s, boolean includeMessages) {
        return toSessionResponse(s, includeMessages, DEFAULT_MESSAGE_PAGE_SIZE);
    }

    ChatSessionResponse toSessionResponse(AiChatSession s, boolean includeMessages, int messageLimit) {
        List<AiChatSessionMember> memberRows = sessionMemberRepository.findBySessionIdOrderByCreatedAtAsc(s.getId());
        Set<String> userIdsToLoad = new LinkedHashSet<>();
        userIdsToLoad.add(s.getUserId());
        memberRows.forEach(m -> userIdsToLoad.add(m.getUserId()));

        List<AiChatMessage> msgs = null;
        boolean hasMoreMessages = false;
        if (includeMessages) {
            int safeLimit = messageLimit > 0 ? messageLimit : DEFAULT_MESSAGE_PAGE_SIZE;
            List<AiChatMessage> fetched = messageRepository.findLatestMessages(
                    s.getId(),
                    PageRequest.of(0, safeLimit + 1)
            );
            hasMoreMessages = fetched.size() > safeLimit;
            msgs = new ArrayList<>(hasMoreMessages ? fetched.subList(0, safeLimit) : fetched);
            Collections.reverse(msgs);
            for (AiChatMessage m : msgs) {
                if (m.getSenderUserId() != null && !m.getSenderUserId().isBlank()) {
                    userIdsToLoad.add(m.getSenderUserId());
                }
            }
        }

        Map<String, AppUser> usersById = appUserRepository.findByIdInAndOrganization_Id(userIdsToLoad, s.getOrgId())
                .stream()
                .collect(Collectors.toMap(AppUser::getId, u -> u, (a, b) -> a));

        ChatParticipantDto ownerDto = toParticipantDto(usersById.get(s.getUserId()), true, s.getCreatedAt());
        List<ChatParticipantDto> sharedMemberDtos = memberRows.stream()
                .map(row -> toParticipantDto(usersById.get(row.getUserId()), false, row.getCreatedAt()))
                .filter(Objects::nonNull)
                .toList();

        List<ChatMessageResponse> msgResponses = null;
        if (includeMessages && msgs != null) {
            Map<String, AiExecutionPlan> plansById = new HashMap<>();
            planRepository.findBySessionIdOrderByCreatedAtDesc(s.getId())
                    .forEach(p -> plansById.put(p.getId(), p));
            msgResponses = msgs.stream()
                    .map(m -> toMessageResponse(m, plansById, usersById, s.getUserId()))
                    .toList();
        }
        return ChatSessionResponse.builder()
                .id(s.getId())
                .title(s.getTitle())
                .ownerUserId(s.getUserId())
                .owner(ownerDto)
                .isShared(!sharedMemberDtos.isEmpty())
                .sharedMembers(sharedMemberDtos)
                .contextType(s.getContextType())
                .contextId(s.getContextId())
                .contextName(s.getContextName())
                .createdAt(s.getCreatedAt())
                .updatedAt(s.getUpdatedAt())
                .messages(msgResponses)
                .hasMoreMessages(hasMoreMessages)
                .build();
    }

    ChatMessageResponse toMessageResponse(AiChatMessage m, Map<String, AiExecutionPlan> plansById) {
        return toMessageResponse(m, plansById, null, null);
    }

    ChatMessageResponse toMessageResponse(
            AiChatMessage m,
            Map<String, AiExecutionPlan> plansById,
            Map<String, AppUser> usersById,
            String fallbackOwnerUserId
    ) {
        ExecutionPlanResponse planDto = null;
        if (m.getPlanId() != null) {
            AiExecutionPlan plan = plansById != null ? plansById.get(m.getPlanId()) : null;
            if (plan == null) {
                plan = planRepository.findById(m.getPlanId()).orElse(null);
            }
            if (plan != null) {
                planDto = toPlanResponse(plan);
            }
        }

        String effectiveSenderId = m.getSenderUserId();
        if ((effectiveSenderId == null || effectiveSenderId.isBlank()) && "USER".equalsIgnoreCase(m.getRole())) {
            effectiveSenderId = fallbackOwnerUserId != null ? fallbackOwnerUserId : UserContext.getCurrentUserId();
        }

        String senderName = null;
        String senderInitials = null;
        String senderAvatarColor = null;

        if (effectiveSenderId != null && !effectiveSenderId.isBlank()) {
            AppUser sender = usersById != null ? usersById.get(effectiveSenderId) : null;
            if (sender == null) {
                sender = appUserRepository.findById(effectiveSenderId).orElse(null);
            }
            if (sender != null) {
                senderName = sender.getFullName();
                senderInitials = sender.getDisplayInitials() != null && !sender.getDisplayInitials().isBlank()
                        ? sender.getDisplayInitials()
                        : deriveInitials(sender.getFullName());
                senderAvatarColor = sender.getAvatarColor() != null && !sender.getAvatarColor().isBlank()
                        ? sender.getAvatarColor()
                        : "#534AB7";
            }
        }

        return ChatMessageResponse.builder()
                .id(m.getId())
                .sessionId(m.getSessionId())
                .senderUserId(effectiveSenderId)
                .senderName(senderName)
                .senderInitials(senderInitials)
                .senderAvatarColor(senderAvatarColor)
                .role(m.getRole())
                .content(m.getContent())
                .markdownFileName(m.getMarkdownFileName())
                .markdownContent(m.getMarkdownContent())
                .providerUsed(m.getProviderUsed())
                .modelUsed(m.getModelUsed())
                .keySource(m.getKeySource())
                .plan(planDto)
                .createdAt(m.getCreatedAt())
                .build();
    }

    ExecutionPlanResponse toPlanResponse(AiExecutionPlan p) {
        return ExecutionPlanResponse.builder()
                .id(p.getId())
                .sessionId(p.getSessionId())
                .title(p.getTitle())
                .summary(p.getSummary())
                .status(p.getStatus())
                .contextType(p.getContextType())
                .contextId(p.getContextId())
                .steps(parseStepsJson(p.getStepsJson()))
                .executionLogs(parseLogsJson(p.getExecutionLogJson()))
                .resultEntityType(p.getResultEntityType())
                .resultEntityId(p.getResultEntityId())
                .confirmedAt(p.getConfirmedAt())
                .completedAt(p.getCompletedAt())
                .createdAt(p.getCreatedAt())
                .build();
    }

    List<PlanStepDto> parseStepsJson(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<PlanStepDto>>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    List<String> parseLogsJson(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "[]";
        }
    }
}
