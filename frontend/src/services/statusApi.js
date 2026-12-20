const PRIMARY_BASE = `${process.env.REACT_APP_API_URL || 'http://localhost:8080/api/v1'}/status`;
const FALLBACK_BASE = 'http://localhost:8091/api/v1/status';

let activeBase = PRIMARY_BASE;

/**
 * Fetch JSON from primary gateway endpoint, falling back to direct status-service (8091)
 * if the gateway (8080) is unreachable or returns a server/network error.
 */
async function fetchWithFallback(path, options = {}) {
  try {
    const res = await fetch(`${activeBase}${path}`, options);
    if (!res.ok) {
      throw new Error(`HTTP ${res.status}`);
    }
    const text = await res.text();
    return text ? JSON.parse(text) : null;
  } catch (err) {
    if (activeBase !== FALLBACK_BASE) {
      const fallbackRes = await fetch(`${FALLBACK_BASE}${path}`, options);
      if (!fallbackRes.ok) {
        throw new Error(`HTTP ${fallbackRes.status}`);
      }
      activeBase = FALLBACK_BASE;
      const text = await fallbackRes.text();
      return text ? JSON.parse(text) : null;
    }
    throw err;
  }
}

export const getServices = () => fetchWithFallback('/services');

export const getServicesStreamUrl = (useFallback = false) =>
  `${useFallback ? FALLBACK_BASE : activeBase}/services/stream`;

export const getLogs = (name, tail = 200) =>
  fetchWithFallback(`/services/${encodeURIComponent(name)}/logs?tail=${tail}`);

export const getLogsStreamUrl = (name, useFallback = false) =>
  `${useFallback ? FALLBACK_BASE : activeBase}/services/${encodeURIComponent(name)}/logs/stream`;

export const restartService = (name) => {
  const token = typeof window !== 'undefined' ? window.localStorage?.getItem('ds_access_token') : null;
  const headers = token ? { Authorization: `Bearer ${token}` } : {};
  return fetchWithFallback(`/services/${encodeURIComponent(name)}/restart`, {
    method: 'POST',
    headers,
  });
};

export const resetStatusApiBase = () => {
  activeBase = PRIMARY_BASE;
};

export default {
  getServices,
  getServicesStreamUrl,
  getLogs,
  getLogsStreamUrl,
  restartService,
  resetStatusApiBase,
};
