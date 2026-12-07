package com.datashifter.ai.services;

import com.datashifter.common.dtos.AiDtos.AiApiKeyResponse;
import com.datashifter.common.enums.AiKeyScope;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.exceptions.ResourceNotFoundException;
import com.datashifter.common.models.AiApiKey;
import com.datashifter.common.repositories.AiApiKeyRepository;
import com.datashifter.common.security.UserContext;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Helper for API key authorization, masking, failure classification,
 * system key parsing, and Ollama endpoint reachability checks.
 */
@Component
@RequiredArgsConstructor
class AiKeyValidationHelper {

    private final AiApiKeyRepository apiKeyRepository;

    @Value("${datashifter.ai.groq.api-keys:}")
    private String systemGroqApiKeysRaw;

    @Value("${datashifter.ai.ollama.enabled:true}")
    private boolean ollamaEnabled;

    @Value("${datashifter.ai.ollama.base-url:http://localhost:11434}")
    private String defaultOllamaBaseUrl;

    List<String> parseSystemGroqKeys() {
        if (systemGroqApiKeysRaw == null || systemGroqApiKeysRaw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(systemGroqApiKeysRaw.split("[,;\\s]+"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    String resolveEffectiveOllamaBaseUrl(String rawUrl) {
        String candidateUrl = (rawUrl != null && !rawUrl.isBlank()) ? rawUrl.trim() : defaultOllamaBaseUrl;
        if (candidateUrl.endsWith("/")) {
            candidateUrl = candidateUrl.substring(0, candidateUrl.length() - 1);
        }
        if (checkOllamaEndpoint(candidateUrl)) {
            return candidateUrl;
        }
        // When running inside Docker on macOS/Windows, localhost:11434 in UI maps to host.docker.internal:11434
        if (candidateUrl.contains("localhost") || candidateUrl.contains("127.0.0.1")) {
            String dockerHostUrl = candidateUrl
                    .replace("localhost", "host.docker.internal")
                    .replace("127.0.0.1", "host.docker.internal");
            if (checkOllamaEndpoint(dockerHostUrl)) {
                return dockerHostUrl;
            }
        }
        if (!candidateUrl.equals(defaultOllamaBaseUrl) && checkOllamaEndpoint(defaultOllamaBaseUrl)) {
            return defaultOllamaBaseUrl;
        }
        return candidateUrl;
    }

    boolean isOllamaReachable(String baseUrl) {
        if (!ollamaEnabled) {
            return false;
        }
        String target = (baseUrl != null && !baseUrl.isBlank()) ? baseUrl.trim() : defaultOllamaBaseUrl;
        if (checkOllamaEndpoint(target)) {
            return true;
        }
        if (target.contains("localhost") || target.contains("127.0.0.1")) {
            String dockerHostUrl = target
                    .replace("localhost", "host.docker.internal")
                    .replace("127.0.0.1", "host.docker.internal");
            return checkOllamaEndpoint(dockerHostUrl);
        }
        return false;
    }

    private boolean checkOllamaEndpoint(String baseUrl) {
        try {
            URI uri = URI.create(baseUrl + "/api/tags");
            HttpURLConnection conn = (HttpURLConnection) uri.toURL().openConnection();
            conn.setConnectTimeout(800);
            conn.setReadTimeout(800);
            conn.setRequestMethod("GET");
            int code = conn.getResponseCode();
            return code >= 200 && code < 400;
        } catch (Exception e) {
            return false;
        }
    }

    AiApiKey findAuthorizedKey(String id) {
        AiApiKey entity = apiKeyRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("AiApiKey", id));
        String userId = UserContext.getCurrentUserId();
        String orgId = UserContext.getCurrentOrgId();

        if (entity.getScope() == AiKeyScope.USER && !Objects.equals(entity.getUserId(), userId)) {
            throw new DatashifterException("Access denied to this user API key");
        }
        if (!Objects.equals(entity.getOrgId(), orgId)) {
            throw new DatashifterException("Access denied to this organization API key");
        }
        return entity;
    }

    String classifyFailureStatus(String err) {
        if (err == null) {
            return "FAILED";
        }
        String lower = err.toLowerCase();
        if (lower.contains("401") || lower.contains("invalid_api_key") || lower.contains("expired") || lower.contains("unauthorized")) {
            return "EXPIRED";
        }
        if (lower.contains("429") || lower.contains("rate_limit") || lower.contains("rate limit") || lower.contains("quota")) {
            return "RATE_LIMITED";
        }
        return "FAILED";
    }

    String maskApiKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            return "(none)";
        }
        if (rawKey.length() <= 8) {
            return "****" + rawKey.substring(Math.max(0, rawKey.length() - 2));
        }
        return rawKey.substring(0, 4) + "••••••••" + rawKey.substring(rawKey.length() - 4);
    }

    AiApiKeyResponse toResponse(AiApiKey e) {
        return AiApiKeyResponse.builder()
                .id(e.getId())
                .scope(e.getScope())
                .userId(e.getUserId())
                .orgId(e.getOrgId())
                .provider(e.getProvider())
                .label(e.getLabel())
                .maskedKey(e.getMaskedKey())
                .baseUrl(e.getBaseUrl())
                .modelName(e.getModelName())
                .priorityOrder(e.getPriorityOrder())
                .isActive(e.getIsActive())
                .status(e.getStatus())
                .failureCount(e.getFailureCount())
                .lastError(e.getLastError())
                .lastUsedAt(e.getLastUsedAt())
                .lastFailedAt(e.getLastFailedAt())
                .cooldownUntil(e.getCooldownUntil())
                .createdAt(e.getCreatedAt())
                .build();
    }
}
