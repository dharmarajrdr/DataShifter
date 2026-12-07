package com.datashifter.ai.services;

import com.datashifter.common.dtos.AiDtos.*;
import com.datashifter.common.enums.AiContextType;
import com.datashifter.common.exceptions.DatashifterException;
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
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Manages Beetel chat sessions, member sharing, and message pagination.
 */
@Component
@RequiredArgsConstructor
class BeetelSessionManager {

    private final AiChatSessionRepository sessionRepository;
    private final AiChatSessionMemberRepository sessionMemberRepository;
    private final AiChatMessageRepository messageRepository;
    private final AiExecutionPlanRepository planRepository;
    private final CommonAppUserRepository appUserRepository;
    private final BeetelSessionHelper sessionHelper;

    @Value("${datashifter.ai.agent-name:Beetel}")
    private String agentName;

    @Transactional(readOnly = true)
    List<ChatParticipantDto> listOrganizationMembers(String search, Integer limit) {
        String orgId = UserContext.getCurrentOrgId();
        var stream = appUserRepository.findByOrganization_IdAndIsActiveTrueOrderByFullNameAsc(orgId)
                .stream();
        if (search != null && !search.trim().isEmpty()) {
            String q = search.trim().toLowerCase();
            stream = stream.filter(u ->
                    (u.getFullName() != null && u.getFullName().toLowerCase().contains(q)) ||
                    (u.getAccount() != null && u.getAccount().getEmail() != null && u.getAccount().getEmail().toLowerCase().contains(q)) ||
                    (u.getRole() != null && u.getRole().getName() != null && u.getRole().getName().toLowerCase().contains(q))
            );
        }
        if (limit != null && limit > 0) {
            stream = stream.limit(limit);
        }
        return stream.map(u -> sessionHelper.toParticipantDto(u, false, null)).toList();
    }

    @Transactional(readOnly = true)
    List<ChatSessionResponse> listSessions(AiContextType contextType, String contextId) {
        String userId = UserContext.getCurrentUserId();
        String orgId = UserContext.getCurrentOrgId();

        List<AiChatSession> sessions;
        if (contextType != null && contextType != AiContextType.NONE && contextId != null && !contextId.isBlank()) {
            sessions = sessionRepository.findAccessibleSessionsByUserAndOrgAndContext(
                    userId, orgId, contextType, contextId);
        } else {
            sessions = sessionRepository.findAccessibleSessionsByUserAndOrg(userId, orgId);
        }

        return sessions.stream()
                .map(s -> sessionHelper.toSessionResponse(s, false))
                .toList();
    }

    @Transactional
    ChatSessionResponse createSession(CreateChatSessionRequest request) {
        String userId = UserContext.getCurrentUserId();
        String orgId = UserContext.getCurrentOrgId();

        AiContextType ctxType = request != null && request.getContextType() != null
                ? request.getContextType()
                : AiContextType.NONE;
        String ctxId = request != null ? request.getContextId() : null;
        String ctxName = request != null ? request.getContextName() : null;
        String title = request != null && request.getTitle() != null && !request.getTitle().isBlank()
                ? request.getTitle().trim()
                : (ctxName != null && !ctxName.isBlank() ? agentName + " • " + ctxName : "New " + agentName + " Chat");

        AiChatSession session = AiChatSession.builder()
                .userId(userId)
                .orgId(orgId)
                .title(title)
                .contextType(ctxType)
                .contextId(ctxId)
                .contextName(ctxName)
                .build();

        session = sessionRepository.save(session);
        return sessionHelper.toSessionResponse(session, true);
    }

    @Transactional(readOnly = true)
    ChatSessionResponse getSession(String sessionId, Integer limit) {
        AiChatSession session = sessionHelper.findAuthorizedSession(sessionId);
        int safeLimit = (limit != null && limit > 0 && limit <= 100) ? limit : BeetelSessionHelper.DEFAULT_MESSAGE_PAGE_SIZE;
        return sessionHelper.toSessionResponse(session, true, safeLimit);
    }

    @Transactional(readOnly = true)
    ChatMessagePageResponse getSessionMessagesPage(String sessionId, String beforeMessageId, Integer limit) {
        AiChatSession session = sessionHelper.findAuthorizedSession(sessionId);
        int safeLimit = (limit != null && limit > 0 && limit <= 100) ? limit : BeetelSessionHelper.DEFAULT_MESSAGE_PAGE_SIZE;

        List<AiChatMessage> fetched;
        if (beforeMessageId != null && !beforeMessageId.isBlank()) {
            AiChatMessage anchor = messageRepository.findById(beforeMessageId.trim()).orElse(null);
            if (anchor == null || !session.getId().equals(anchor.getSessionId())) {
                return ChatMessagePageResponse.builder()
                        .messages(List.of())
                        .hasMoreMessages(false)
                        .build();
            }
            fetched = messageRepository.findOlderMessages(
                    session.getId(),
                    anchor.getCreatedAt(),
                    anchor.getId(),
                    PageRequest.of(0, safeLimit + 1)
            );
        } else {
            fetched = messageRepository.findLatestMessages(
                    session.getId(),
                    PageRequest.of(0, safeLimit + 1)
            );
        }

        boolean hasMore = fetched.size() > safeLimit;
        List<AiChatMessage> pageMessages = new ArrayList<>(
                hasMore ? fetched.subList(0, safeLimit) : fetched
        );
        Collections.reverse(pageMessages);

        Set<String> userIdsToLoad = new LinkedHashSet<>();
        userIdsToLoad.add(session.getUserId());
        for (AiChatMessage m : pageMessages) {
            if (m.getSenderUserId() != null && !m.getSenderUserId().isBlank()) {
                userIdsToLoad.add(m.getSenderUserId());
            }
        }
        Map<String, AppUser> usersById = appUserRepository.findByIdInAndOrganization_Id(userIdsToLoad, session.getOrgId())
                .stream()
                .collect(Collectors.toMap(AppUser::getId, u -> u, (a, b) -> a));

        Map<String, AiExecutionPlan> plansById = new HashMap<>();
        planRepository.findBySessionIdOrderByCreatedAtDesc(session.getId())
                .forEach(p -> plansById.put(p.getId(), p));

        List<ChatMessageResponse> msgResponses = pageMessages.stream()
                .map(m -> sessionHelper.toMessageResponse(m, plansById, usersById, session.getUserId()))
                .toList();

        return ChatMessagePageResponse.builder()
                .messages(msgResponses)
                .hasMoreMessages(hasMore)
                .build();
    }

    @Transactional
    ChatSessionResponse shareSession(String sessionId, ShareChatSessionRequest request) {
        String currentUserId = UserContext.getCurrentUserId();
        String currentOrgId = UserContext.getCurrentOrgId();

        // Any member who already has access (owner or shared member in same org) can share with more org members
        AiChatSession session = sessionHelper.findAuthorizedSession(sessionId);

        if (request == null || request.getMemberUserIds() == null || request.getMemberUserIds().isEmpty()) {
            throw new DatashifterException("Please select at least one organization member to share with.");
        }

        Set<String> requestedIds = request.getMemberUserIds().stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));

        if (requestedIds.isEmpty()) {
            throw new DatashifterException("Please select at least one organization member to share with.");
        }

        // Strict same-organization check: verify ALL requested user IDs belong to currentOrgId
        List<AppUser> orgUsers = appUserRepository.findByIdInAndOrganization_Id(requestedIds, currentOrgId);
        Map<String, AppUser> validUsersById = orgUsers.stream()
                .filter(u -> Boolean.TRUE.equals(u.getIsActive()))
                .collect(Collectors.toMap(AppUser::getId, u -> u, (a, b) -> a));

        if (validUsersById.size() != requestedIds.size()) {
            throw new DatashifterException("Cannot share conversation with users outside your organization.");
        }

        Set<String> existingMemberIds = sessionMemberRepository.findBySessionIdOrderByCreatedAtAsc(sessionId)
                .stream()
                .map(AiChatSessionMember::getUserId)
                .collect(Collectors.toSet());

        List<AppUser> newlyGrantedUsers = new ArrayList<>();
        for (String targetUserId : requestedIds) {
            if (targetUserId.equals(session.getUserId()) || existingMemberIds.contains(targetUserId)) {
                continue;
            }
            AiChatSessionMember member = AiChatSessionMember.builder()
                    .sessionId(session.getId())
                    .orgId(currentOrgId)
                    .userId(targetUserId)
                    .grantedByUserId(currentUserId)
                    .build();
            sessionMemberRepository.save(member);
            AppUser targetUser = validUsersById.get(targetUserId);
            if (targetUser != null) {
                newlyGrantedUsers.add(targetUser);
            }
        }

        if (!newlyGrantedUsers.isEmpty()) {
            AppUser granter = appUserRepository.findById(currentUserId).orElse(null);
            String granterName = granter != null && granter.getFullName() != null && !granter.getFullName().isBlank()
                    ? granter.getFullName()
                    : "A member";

            List<String> firstThreeNames = newlyGrantedUsers.stream()
                    .limit(3)
                    .map(u -> "**" + u.getFullName() + "**")
                    .toList();
            String targetsText;
            int extraCount = newlyGrantedUsers.size() - 3;
            if (extraCount > 0) {
                targetsText = String.join(", ", firstThreeNames)
                        + " and **" + extraCount + (extraCount == 1 ? " other**" : " others**");
            } else if (firstThreeNames.size() == 1) {
                targetsText = firstThreeNames.get(0);
            } else if (firstThreeNames.size() == 2) {
                targetsText = firstThreeNames.get(0) + " and " + firstThreeNames.get(1);
            } else {
                targetsText = firstThreeNames.get(0) + ", " + firstThreeNames.get(1) + ", and " + firstThreeNames.get(2);
            }

            AiChatMessage auditMsg = AiChatMessage.builder()
                    .sessionId(session.getId())
                    .senderUserId(currentUserId)
                    .role("AUDIT")
                    .content("**" + granterName + "** granted access to " + targetsText)
                    .build();
            messageRepository.save(auditMsg);
        }

        session.setUpdatedAt(Instant.now());
        session = sessionRepository.save(session);
        return sessionHelper.toSessionResponse(session, true);
    }

    @Transactional
    ChatSessionResponse updateSessionContext(String sessionId, UpdateSessionContextRequest request) {
        AiChatSession session = sessionHelper.findAuthorizedSession(sessionId);
        session.setContextType(request.getContextType() != null ? request.getContextType() : AiContextType.NONE);
        session.setContextId(request.getContextId());
        session.setContextName(request.getContextName());
        session = sessionRepository.save(session);
        return sessionHelper.toSessionResponse(session, true);
    }

    @Transactional
    void deleteSession(String sessionId) {
        throw new DatashifterException("Conversations cannot be deleted.");
    }
}
