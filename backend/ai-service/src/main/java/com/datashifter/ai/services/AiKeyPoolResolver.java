package com.datashifter.ai.services;

import com.datashifter.ai.services.AiKeyManagementService.ResolvedLlmCandidate;
import com.datashifter.common.enums.AiKeyScope;
import com.datashifter.common.enums.AiProviderType;
import com.datashifter.common.models.AiApiKey;
import com.datashifter.common.utils.EncryptionUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Resolves and orders DB-backed and system-level LLM API key candidates.
 */
@Component
@RequiredArgsConstructor
class AiKeyPoolResolver {

    private final AiKeyValidationHelper validationHelper;

    @Value("${datashifter.ai.groq.base-url:https://api.groq.com/openai}")
    private String defaultGroqBaseUrl;

    @Value("${datashifter.ai.groq.default-model:openai/gpt-oss-120b}")
    private String defaultGroqModel;

    @Value("${datashifter.ai.ollama.enabled:true}")
    private boolean ollamaEnabled;

    @Value("${datashifter.ai.ollama.base-url:http://localhost:11434}")
    private String defaultOllamaBaseUrl;

    @Value("${datashifter.ai.ollama.default-model:gemma4:12b}")
    private String defaultOllamaModel;

    List<ResolvedLlmCandidate> orderDbCandidates(List<AiApiKey> keys, AiProviderType preferredProvider) {
        Instant now = Instant.now();
        List<AiApiKey> ready = new ArrayList<>();
        List<AiApiKey> coolingDown = new ArrayList<>();

        for (AiApiKey key : keys) {
            if (key.getCooldownUntil() == null || key.getCooldownUntil().isBefore(now)) {
                ready.add(key);
            } else {
                coolingDown.add(key);
            }
        }
        // Sort cooling-down keys by earliest expiry as last-resort fallback within the user/org pool
        coolingDown.sort(Comparator.comparing(AiApiKey::getCooldownUntil));

        List<AiApiKey> combined = new ArrayList<>(ready);
        combined.addAll(coolingDown);

        if (preferredProvider != null) {
            combined.sort(Comparator.comparing(k -> k.getProvider() == preferredProvider ? 0 : 1));
        }

        List<ResolvedLlmCandidate> result = new ArrayList<>();
        for (AiApiKey k : combined) {
            String decrypted = k.getEncryptedApiKey() != null && !k.getEncryptedApiKey().isBlank()
                    ? EncryptionUtil.decrypt(k.getEncryptedApiKey())
                    : "";
            result.add(new ResolvedLlmCandidate(
                    k.getId(),
                    k.getScope(),
                    k.getProvider(),
                    k.getLabel(),
                    decrypted,
                    k.getBaseUrl() != null && !k.getBaseUrl().isBlank()
                            ? k.getBaseUrl()
                            : (k.getProvider() == AiProviderType.OLLAMA ? defaultOllamaBaseUrl : defaultGroqBaseUrl),
                    k.getModelName() != null && !k.getModelName().isBlank()
                            ? k.getModelName()
                            : (k.getProvider() == AiProviderType.OLLAMA ? defaultOllamaModel : defaultGroqModel),
                    null
            ));
        }
        return result;
    }

    List<ResolvedLlmCandidate> buildSystemCandidatePool(
            AiProviderType preferredProvider,
            Map<Integer, Instant> systemKeyCooldowns,
            AtomicInteger currentSystemKeyIndex
    ) {
        List<String> sysKeys = validationHelper.parseSystemGroqKeys();
        List<ResolvedLlmCandidate> groqCandidates = new ArrayList<>();
        Instant now = Instant.now();

        if (!sysKeys.isEmpty()) {
            int n = sysKeys.size();
            int startIdx = Math.floorMod(currentSystemKeyIndex.get(), n);
            List<ResolvedLlmCandidate> cooling = new ArrayList<>();

            for (int offset = 0; offset < n; offset++) {
                int idx = (startIdx + offset) % n;
                String rawKey = sysKeys.get(idx);
                Instant cooldown = systemKeyCooldowns.get(idx);
                ResolvedLlmCandidate candidate = new ResolvedLlmCandidate(
                        "SYSTEM-GROQ-" + (idx + 1),
                        AiKeyScope.SYSTEM,
                        AiProviderType.GROQ,
                        "System Groq Key #" + (idx + 1),
                        rawKey,
                        defaultGroqBaseUrl,
                        defaultGroqModel,
                        idx
                );
                if (cooldown == null || cooldown.isBefore(now)) {
                    groqCandidates.add(candidate);
                } else {
                    cooling.add(candidate);
                }
            }
            groqCandidates.addAll(cooling);
        }

        List<ResolvedLlmCandidate> ollamaCandidates = new ArrayList<>();
        if (ollamaEnabled) {
            ollamaCandidates.add(new ResolvedLlmCandidate(
                    "SYSTEM-OLLAMA",
                    AiKeyScope.SYSTEM,
                    AiProviderType.OLLAMA,
                    "Local Ollama (" + defaultOllamaModel + ")",
                    "ollama",
                    defaultOllamaBaseUrl,
                    defaultOllamaModel,
                    null
            ));
        }

        List<ResolvedLlmCandidate> combined = new ArrayList<>();
        if (preferredProvider == AiProviderType.OLLAMA) {
            combined.addAll(ollamaCandidates);
            combined.addAll(groqCandidates);
        } else {
            combined.addAll(groqCandidates);
            combined.addAll(ollamaCandidates);
        }
        return combined;
    }

    Optional<ResolvedLlmCandidate> getLocalOllamaFallbackCandidate() {
        if (!ollamaEnabled) {
            return Optional.empty();
        }
        String effectiveUrl = validationHelper.resolveEffectiveOllamaBaseUrl(defaultOllamaBaseUrl);
        if (!validationHelper.isOllamaReachable(effectiveUrl)) {
            return Optional.empty();
        }
        return Optional.of(new ResolvedLlmCandidate(
                "SYSTEM-OLLAMA",
                AiKeyScope.SYSTEM,
                AiProviderType.OLLAMA,
                "Local Ollama (" + defaultOllamaModel + ")",
                "ollama",
                effectiveUrl,
                defaultOllamaModel,
                null
        ));
    }
}
