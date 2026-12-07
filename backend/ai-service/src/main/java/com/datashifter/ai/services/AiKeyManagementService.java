package com.datashifter.ai.services;

import com.datashifter.ai.spi.BeetelCapability;
import com.datashifter.common.dtos.AiDtos.*;
import com.datashifter.common.enums.AiKeyScope;
import com.datashifter.common.enums.AiProviderType;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.exceptions.ResourceNotFoundException;
import com.datashifter.common.models.AiApiKey;
import com.datashifter.common.repositories.AiApiKeyRepository;
import com.datashifter.common.security.UserContext;
import com.datashifter.common.utils.EncryptionUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
@RequiredArgsConstructor
@Slf4j
public class AiKeyManagementService {

    private final AiApiKeyRepository apiKeyRepository;
    private final List<BeetelCapability> capabilities;
    private final AiKeyValidationHelper validationHelper;
    private final AiKeyPoolResolver poolResolver;

    @Value("${datashifter.ai.agent-name:Beetel}")
    private String agentName;

    @Value("${datashifter.ai.groq.api-keys:}")
    private String systemGroqApiKeysRaw;

    @Value("${datashifter.ai.groq.base-url:https://api.groq.com/openai}")
    private String defaultGroqBaseUrl;

    @Value("${datashifter.ai.groq.default-model:openai/gpt-oss-120b}")
    private String defaultGroqModel;

    @Value("${datashifter.ai.groq.cooldown-seconds:120}")
    private long cooldownSeconds;

    @Value("${datashifter.ai.ollama.enabled:true}")
    private boolean ollamaEnabled;

    @Value("${datashifter.ai.ollama.base-url:http://localhost:11434}")
    private String defaultOllamaBaseUrl;

    @Value("${datashifter.ai.ollama.default-model:gemma4:12b}")
    private String defaultOllamaModel;

    // Tracks system env key health and current rotation index in memory
    private final Map<Integer, Instant> systemKeyCooldowns = new ConcurrentHashMap<>();
    private final Map<Integer, String> systemKeyLastErrors = new ConcurrentHashMap<>();
    private final AtomicInteger currentSystemKeyIndex = new AtomicInteger(0);

    public record ResolvedLlmCandidate(
            String keyId, // DB ID or "SYSTEM-0", "SYSTEM-1", "SYSTEM-OLLAMA"
            AiKeyScope scope,
            AiProviderType provider,
            String label,
            String apiKey,
            String baseUrl,
            String modelName,
            Integer systemIndex
    ) {}

    @Transactional(readOnly = true)
    public AiKeyPoolStatusResponse getPoolStatus() {
        String userId = UserContext.getCurrentUserId();
        String orgId = UserContext.getCurrentOrgId();

        List<AiApiKey> userEntities = apiKeyRepository.findByScopeAndUserIdOrderByPriorityOrderAscCreatedAtAsc(AiKeyScope.USER, userId);
        List<AiApiKey> orgEntities = apiKeyRepository.findByScopeAndOrgIdOrderByPriorityOrderAscCreatedAtAsc(AiKeyScope.ORG, orgId);

        long activeUserCount = userEntities.stream().filter(k -> Boolean.TRUE.equals(k.getIsActive())).count();
        long activeOrgCount = orgEntities.stream().filter(k -> Boolean.TRUE.equals(k.getIsActive())).count();
        List<String> sysKeys = parseSystemGroqKeys();

        AiKeyScope activeScope;
        if (activeUserCount > 0) {
            activeScope = AiKeyScope.USER;
        } else if (activeOrgCount > 0) {
            activeScope = AiKeyScope.ORG;
        } else {
            activeScope = AiKeyScope.SYSTEM;
        }

        return AiKeyPoolStatusResponse.builder()
                .agentName(agentName)
                .activeScope(activeScope)
                .userKeyCount((int) activeUserCount)
                .orgKeyCount((int) activeOrgCount)
                .systemKeyCount(sysKeys.size())
                .ollamaAvailable(isOllamaReachable(defaultOllamaBaseUrl))
                .defaultGroqModel(defaultGroqModel)
                .defaultOllamaModel(defaultOllamaModel)
                .userKeys(userEntities.stream().map(this::toResponse).toList())
                .orgKeys(orgEntities.stream().map(this::toResponse).toList())
                .registeredCapabilities(capabilities.stream()
                        .filter(BeetelCapability::isEnabled)
                        .map(BeetelCapability::getDisplayName)
                        .toList())
                .build();
    }

    @Transactional
    public AiApiKeyResponse createKey(CreateAiApiKeyRequest request) {
        String userId = UserContext.getCurrentUserId();
        String orgId = UserContext.getCurrentOrgId();

        AiKeyScope scope = request.getScope() != null ? request.getScope() : AiKeyScope.USER;
        if (scope == AiKeyScope.SYSTEM) {
            throw new DatashifterException("Cannot create SYSTEM-scoped keys via API.");
        }

        AiProviderType provider = request.getProvider() != null ? request.getProvider() : AiProviderType.GROQ;
        String label = request.getLabel() != null && !request.getLabel().isBlank()
                ? request.getLabel().trim()
                : provider.name() + " Key";

        String rawKey = request.getApiKey() != null ? request.getApiKey().trim() : "";
        if (provider == AiProviderType.GROQ && rawKey.isBlank()) {
            throw new DatashifterException("API key is required for Groq provider.");
        }

        String encrypted = rawKey.isBlank() ? null : EncryptionUtil.encrypt(rawKey);
        String masked = maskApiKey(rawKey);

        String baseUrl = request.getBaseUrl() != null && !request.getBaseUrl().isBlank()
                ? request.getBaseUrl().trim()
                : (provider == AiProviderType.OLLAMA ? defaultOllamaBaseUrl : defaultGroqBaseUrl);

        String modelName = request.getModelName() != null && !request.getModelName().isBlank()
                ? request.getModelName().trim()
                : (provider == AiProviderType.OLLAMA ? defaultOllamaModel : defaultGroqModel);

        int nextPriority = request.getPriorityOrder() != null ? request.getPriorityOrder() : 0;

        AiApiKey entity = AiApiKey.builder()
                .scope(scope)
                .userId(scope == AiKeyScope.USER ? userId : null)
                .orgId(orgId)
                .provider(provider)
                .label(label)
                .encryptedApiKey(encrypted)
                .maskedKey(masked)
                .baseUrl(baseUrl)
                .modelName(modelName)
                .priorityOrder(nextPriority)
                .isActive(request.getIsActive() != null ? request.getIsActive() : true)
                .status("ACTIVE")
                .failureCount(0)
                .build();

        entity = apiKeyRepository.save(entity);
        log.info("Created {} AI API key '{}' ({}) for org {}", scope, label, provider, orgId);
        return toResponse(entity);
    }

    @Transactional
    public AiApiKeyResponse updateKey(String id, UpdateAiApiKeyRequest request) {
        AiApiKey entity = findAuthorizedKey(id);

        if (request.getLabel() != null && !request.getLabel().isBlank()) {
            entity.setLabel(request.getLabel().trim());
        }
        if (request.getApiKey() != null && !request.getApiKey().isBlank()) {
            String trimmed = request.getApiKey().trim();
            entity.setEncryptedApiKey(EncryptionUtil.encrypt(trimmed));
            entity.setMaskedKey(maskApiKey(trimmed));
            entity.setStatus("ACTIVE");
            entity.setFailureCount(0);
            entity.setLastError(null);
            entity.setCooldownUntil(null);
        }
        if (request.getBaseUrl() != null && !request.getBaseUrl().isBlank()) {
            entity.setBaseUrl(request.getBaseUrl().trim());
        }
        if (request.getModelName() != null && !request.getModelName().isBlank()) {
            entity.setModelName(request.getModelName().trim());
        }
        if (request.getPriorityOrder() != null) {
            entity.setPriorityOrder(request.getPriorityOrder());
        }
        if (request.getIsActive() != null) {
            entity.setIsActive(request.getIsActive());
            if (Boolean.TRUE.equals(request.getIsActive())) {
                entity.setStatus("ACTIVE");
                entity.setCooldownUntil(null);
            }
        }

        entity = apiKeyRepository.save(entity);
        return toResponse(entity);
    }

    @Transactional
    public void deleteKey(String id) {
        AiApiKey entity = findAuthorizedKey(id);
        apiKeyRepository.delete(entity);
    }

    @Transactional
    public AiApiKeyResponse resetKeyHealth(String id) {
        AiApiKey entity = findAuthorizedKey(id);
        entity.setStatus("ACTIVE");
        entity.setFailureCount(0);
        entity.setLastError(null);
        entity.setCooldownUntil(null);
        return toResponse(apiKeyRepository.save(entity));
    }

    /**
     * Resolves the ordered list of LLM candidates to try for the current request.
     * Hierarchy:
     *   1. USER keys (highest priority)
     *   2. ORG keys (used after USER keys or when no USER keys exist; bypasses SYSTEM keys)
     *   3. SYSTEM keys (.env GROQ_API_KEYS + local Ollama fallback)
     */
    @Transactional(readOnly = true)
    public List<ResolvedLlmCandidate> resolveCandidatePool(String userId, String orgId, AiProviderType preferredProvider) {
        return resolveCandidatePool(userId, null, orgId, preferredProvider);
    }

    @Transactional(readOnly = true)
    public List<ResolvedLlmCandidate> resolveCandidatePool(
            String userId,
            String sessionOwnerUserId,
            String orgId,
            AiProviderType preferredProvider
    ) {
        List<AiApiKey> userKeys = userId != null
                ? apiKeyRepository.findByScopeAndUserIdAndIsActiveTrueOrderByPriorityOrderAscCreatedAtAsc(AiKeyScope.USER, userId)
                : List.of();

        List<AiApiKey> ownerKeys = (sessionOwnerUserId != null && !sessionOwnerUserId.isBlank() && !sessionOwnerUserId.equals(userId))
                ? apiKeyRepository.findByScopeAndUserIdAndIsActiveTrueOrderByPriorityOrderAscCreatedAtAsc(AiKeyScope.USER, sessionOwnerUserId)
                : List.of();

        List<AiApiKey> orgKeys = orgId != null
                ? apiKeyRepository.findByScopeAndOrgIdAndIsActiveTrueOrderByPriorityOrderAscCreatedAtAsc(AiKeyScope.ORG, orgId)
                : List.of();

        if (!userKeys.isEmpty() || !ownerKeys.isEmpty() || !orgKeys.isEmpty()) {
            List<ResolvedLlmCandidate> pool = new ArrayList<>();
            if (!userKeys.isEmpty()) {
                pool.addAll(poolResolver.orderDbCandidates(userKeys, preferredProvider));
            }
            if (!ownerKeys.isEmpty()) {
                pool.addAll(poolResolver.orderDbCandidates(ownerKeys, preferredProvider));
            }
            if (!orgKeys.isEmpty()) {
                pool.addAll(poolResolver.orderDbCandidates(orgKeys, preferredProvider));
            }
            return pool;
        }

        // Fallback to System .env keys + Ollama
        return poolResolver.buildSystemCandidatePool(preferredProvider, systemKeyCooldowns, currentSystemKeyIndex);
    }

    @Transactional
    public void recordKeySuccess(ResolvedLlmCandidate candidate) {
        if (candidate.scope() == AiKeyScope.SYSTEM) {
            if (candidate.systemIndex() != null) {
                systemKeyCooldowns.remove(candidate.systemIndex());
                systemKeyLastErrors.remove(candidate.systemIndex());
                currentSystemKeyIndex.set(candidate.systemIndex());
            }
            return;
        }
        apiKeyRepository.findById(candidate.keyId()).ifPresent(k -> {
            k.setStatus("ACTIVE");
            k.setLastUsedAt(Instant.now());
            k.setCooldownUntil(null);
            apiKeyRepository.save(k);
        });
    }

    @Transactional
    public void recordKeyFailure(ResolvedLlmCandidate candidate, String errorMessage) {
        Instant now = Instant.now();
        Instant cooldownUntil = now.plusSeconds(cooldownSeconds);
        String status = classifyFailureStatus(errorMessage);

        if (candidate.scope() == AiKeyScope.SYSTEM) {
            if (candidate.systemIndex() != null) {
                systemKeyCooldowns.put(candidate.systemIndex(), cooldownUntil);
                systemKeyLastErrors.put(candidate.systemIndex(), errorMessage);
                // Advance active system key pointer to the next key immediately
                currentSystemKeyIndex.set(candidate.systemIndex() + 1);
                log.warn("System Groq key #{} failed ({}). Switching to next system key in pool.",
                        candidate.systemIndex() + 1, status);
            }
            return;
        }

        apiKeyRepository.findById(candidate.keyId()).ifPresent(k -> {
            k.setFailureCount((k.getFailureCount() != null ? k.getFailureCount() : 0) + 1);
            k.setLastFailedAt(now);
            k.setLastError(errorMessage != null && errorMessage.length() > 500
                    ? errorMessage.substring(0, 500)
                    : errorMessage);
            k.setStatus(status);
            k.setCooldownUntil(cooldownUntil);
            apiKeyRepository.save(k);
            log.warn("{} AI key '{}' ({}) failed with status {}. Switching to next key in pool.",
                    k.getScope(), k.getLabel(), k.getId(), status);
        });
    }

    public List<String> parseSystemGroqKeys() {
        return validationHelper.parseSystemGroqKeys();
    }

    public Optional<ResolvedLlmCandidate> getLocalOllamaFallbackCandidate() {
        return poolResolver.getLocalOllamaFallbackCandidate();
    }

    public String resolveEffectiveOllamaBaseUrl(String rawUrl) {
        return validationHelper.resolveEffectiveOllamaBaseUrl(rawUrl);
    }

    public boolean isOllamaReachable(String baseUrl) {
        return validationHelper.isOllamaReachable(baseUrl);
    }

    private AiApiKey findAuthorizedKey(String id) {
        return validationHelper.findAuthorizedKey(id);
    }

    private String classifyFailureStatus(String err) {
        return validationHelper.classifyFailureStatus(err);
    }

    private String maskApiKey(String rawKey) {
        return validationHelper.maskApiKey(rawKey);
    }

    private AiApiKeyResponse toResponse(AiApiKey e) {
        return validationHelper.toResponse(e);
    }
}
