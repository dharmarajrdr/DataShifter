/**
 * Parses raw LLM provider error strings (e.g., Groq 429/413 JSON payloads)
 * into a clean, human-readable { title, message } object.
 */
export function formatAiError(raw = '') {
  const text = String(raw || 'AI synthesis failed');

  // Extract embedded JSON error message if present
  const jsonMatch = text.match(/\{[\s\S]*"error"\s*:\s*\{[\s\S]*"message"\s*:\s*"([^"]+)"[\s\S]*\}/);
  let extracted = jsonMatch ? jsonMatch[1] : text;

  // Clean up noisy Groq/OpenAI boilerplate
  extracted = extracted
    .replace(/Need more tokens\?\s*Upgrade to Dev Tier today at https:\/\/\S+/gi, '')
    .replace(/in organization `?org_[^`\s]+`?\s+service tier `?[^`\s]+`?\s+on input tokens per minute \(ITPM\):/gi, '—')
    .replace(/\s{2,}/g, ' ')
    .trim();

  if (/\b413\b|too large/i.test(text)) {
    return {
      title: 'Prompt Too Large',
      message: extracted || 'Your message exceeds the model token limit. Please shorten your prompt or split into smaller requests.',
    };
  }
  if (/\b429\b|rate.?limit/i.test(text)) {
    return {
      title: 'AI Provider Rate Limit Reached',
      message: extracted || 'Rate limit reached for the configured AI provider. Please wait a moment and try again.',
    };
  }
  if (/All configured LLM keys\/providers failed/i.test(text)) {
    return {
      title: 'AI Provider Request Failed',
      message: extracted,
    };
  }

  return {
    title: 'AI Request Failed',
    message: extracted,
  };
}
