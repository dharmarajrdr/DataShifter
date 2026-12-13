import { formatAiError } from './aiErrorFormatter';

describe('formatAiError', () => {
  it('formats Groq 429 rate limit JSON error into a clean banner message', () => {
    const raw =
      'All configured LLM keys/providers failed. Attempts: Groq: 429 - {"error":{"message":"Rate limit reached for model `qwen/qwen3.8-27b` in organization `org_01kzpb17aae979khzg2wshxarh` service tier `on_demand` on input tokens per minute (ITPM): Limit 7000, Used 6123, Requested 6413. Please try again in 47.451428571s. Need more tokens? Upgrade to Dev Tier today at https://console.groq.com/settings/billing","type":"tokens","code":"ratelimitexceeded"}}';

    const result = formatAiError(raw);
    expect(result.title).toBe('AI Provider Rate Limit Reached');
    expect(result.message).toContain('Rate limit reached for model `qwen/qwen3.8-27b`');
    expect(result.message).toContain('Limit 7000, Used 6123, Requested 6413');
    expect(result.message).not.toContain('org_01kzpb17aae979khzg2wshxarh');
    expect(result.message).not.toContain('console.groq.com');
  });

  it('formats Groq 413 request too large JSON error', () => {
    const raw =
      'All configured LLM keys/providers failed. Attempts: Groq: 413 - {"error":{"message":"Request too large for model qwen/qwen3.8-27b in organization org_123 service tier on_demand on input tokens per minute (ITPM): Limit 7000, Requested 10610, please reduce your message size and try again.","type":"tokens","code":"ratelimitexceeded"}}';

    const result = formatAiError(raw);
    expect(result.title).toBe('Prompt Too Large');
    expect(result.message).toContain('Request too large for model qwen/qwen3.8-27b');
    expect(result.message).not.toContain('org_123');
  });

  it('handles plain text errors gracefully', () => {
    const result = formatAiError('Connection timed out');
    expect(result.title).toBe('AI Request Failed');
    expect(result.message).toBe('Connection timed out');
  });
});
