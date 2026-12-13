/* ============================================================
   API CLIENT — centralized HTTP client
   
   Toggle between real API and mock data:
     - Set USE_MOCK = true  → returns hardcoded mock data
     - Set USE_MOCK = false → calls real backend via Gateway
   
   Auto-injects JWT token from localStorage into Authorization header.
   ============================================================ */

const API_BASE = process.env.REACT_APP_API_BASE || 'http://localhost:8080/api/v1';

let permissionRefreshPromise = null;

/** Toggle: true = mock data, false = real backend */
export const USE_MOCK = false;

/**
 * Get stored auth token for API requests.
 */
function getAuthToken() {
  return localStorage.getItem('ds_access_token');
}

async function refreshAccessToken() {
  const refreshToken = localStorage.getItem('ds_refresh_token');
  if (!refreshToken) return false;

  if (!permissionRefreshPromise) {
    permissionRefreshPromise = fetch(`${API_BASE}/auth/refresh`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refreshToken }),
    })
      .then(async response => {
        const json = await response.json().catch(() => null);
        if (!response.ok || !json?.data?.accessToken) return false;
        localStorage.setItem('ds_access_token', json.data.accessToken);
        if (json.data.refreshToken) localStorage.setItem('ds_refresh_token', json.data.refreshToken);
        if (json.data.user) localStorage.setItem('ds_user', JSON.stringify(json.data.user));
        window.dispatchEvent(new Event('ds-auth-updated'));
        return true;
      })
      .catch(() => false)
      .finally(() => { permissionRefreshPromise = null; });
  }

  return permissionRefreshPromise;
}

/**
 * Core fetch wrapper with:
 *   - JSON content type
 *   - Auto-inject Authorization: Bearer token
 *   - Response unwrapping (expects { message, data, info, status })
 *   - Error classification
 *   - Timeout (30s default)
 */
const inFlightGets = new Map();

async function request(method, path, body = null, options = {}) {
  const url = `${API_BASE}${path}`;
  const timeout = options.timeout || 30000;

  const controller = new AbortController();
  const timeoutId = setTimeout(() => controller.abort(), timeout);

  try {
    const isMultipart = typeof FormData !== 'undefined' && body instanceof FormData;
    const headers = {
      ...(isMultipart ? {} : { 'Content-Type': 'application/json' }),
      ...options.headers,
    };

    // Auto-inject auth token unless explicitly skipped
    if (!options.skipAuth) {
      const token = getAuthToken();
      if (token) {
        headers['Authorization'] = `Bearer ${token}`;
      }
    }

    const fetchOptions = {
      method,
      headers,
      signal: controller.signal,
    };

    if (body !== null && method !== 'GET') {
      fetchOptions.body = isMultipart ? body : JSON.stringify(body);
    }

    const response = await fetch(url, fetchOptions);

    // Handle non-JSON responses (204 No Content, etc.)
    if (response.status === 204) {
      return { message: 'Success', data: null, info: null, status: 204 };
    }

    const json = await response.json();

    // Handle 401 — token expired or revoked
    if (response.status === 401) {
      localStorage.removeItem('ds_access_token');
      localStorage.removeItem('ds_refresh_token');
      localStorage.removeItem('ds_user');
      window.dispatchEvent(new Event('ds-auth-updated'));
      const publicPaths = ['/', '/login', '/signup', '/onboard', '/forgot-password', '/reset-password', '/roadmap', '/docs'];
      if (!publicPaths.includes(window.location.pathname)) {
        window.location.href = '/login';
      }
      throw new ApiError(json?.message || 'Session expired or revoked. Please log in again.', 401);
    }

    // Handle 403 — permission denied (parse the missing permission from response)
    if (response.status === 403) {
      if (!options.permissionRetried && json?.info?.missingPermission) {
        const refreshed = await refreshAccessToken();
        if (refreshed) {
          return request(method, path, body, { ...options, permissionRetried: true });
        }
      }
      throw new ApiError(
        json.message || 'Access denied',
        403,
        json.info || null   // { missingPermission: "pipeline:create" }
      );
    }

    if (!response.ok) {
      throw new ApiError(
        sanitizeErrorMessage(json.message, response.status),
        response.status,
        json.info
      );
    }

    return json;
  } catch (error) {
    if (error instanceof ApiError) throw error;
    if (error.name === 'AbortError') {
      throw new ApiError('Request timed out', 408);
    }
    if (error.message == 'Failed to fetch') {
      const networkMsg = 'Network error — is the backend running?';
      if (typeof window !== 'undefined' && typeof window.dispatchEvent === 'function') {
        window.dispatchEvent(new CustomEvent('ds-notification', {
          detail: { type: 'error', message: networkMsg, title: 'Network Error' },
        }));
      }
      throw new ApiError(networkMsg, 500);
    }
    throw new ApiError(sanitizeErrorMessage(error.message, error.status || 500), error.status || 500);
  } finally {
    clearTimeout(timeoutId);
  }
}

const TECHNICAL_ERROR_PATTERNS = [
  /jdbc\s+exception/i,
  /executing\s+sql/i,
  /\bsql\s*\[/i,
  /\b(select|insert|update|delete|alter|create|drop)\s+[\s\S]*?\b(from|into|table|set|where)\b/i,
  /psqlexception/i,
  /sqlexception/i,
  /ora-\d{4,5}/i,
  /org\.(hibernate|springframework|postgresql|apache)/i,
  /java\.(lang|sql|io|net|util)\./i,
  /jakarta\.persistence/i,
  /dataaccessexception/i,
  /badsqlgrammarexception/i,
  /column\s+["']?[\w.]+["']?\s+does\s+not\s+exist/i,
  /relation\s+["']?[\w.]+["']?\s+does\s+not\s+exist/i,
  /syntax\s+error\s+at\s+or\s+near/i,
];

/** Returns true if a message contains raw SQL queries, JDBC exceptions, or internal stack traces */
export function isTechnicalOrSqlError(message) {
  if (!message || typeof message !== 'string') return false;
  return TECHNICAL_ERROR_PATTERNS.some((pattern) => pattern.test(message));
}

/** Strips SQL queries and internal server exception traces before displaying in UI */
export function sanitizeErrorMessage(rawMessage, status = 500) {
  if (!rawMessage || typeof rawMessage !== 'string') {
    return status >= 500
      ? 'Something went wrong on our servers. This might be a temporary issue while services restart or are under maintenance.'
      : `Request failed with status ${status}`;
  }
  if (status >= 500 && isTechnicalOrSqlError(rawMessage)) {
    return 'Something went wrong on our servers. This might be a temporary issue while services restart or are under maintenance.';
  }
  if (status >= 500 && /^internal server error\s*:/i.test(rawMessage)) {
    return 'Something went wrong on our servers. This might be a temporary issue while services restart or are under maintenance.';
  }
  return rawMessage;
}

/** Typed API error with status code and optional info */
export class ApiError extends Error {
  constructor(message, status, info = null) {
    super(sanitizeErrorMessage(message, status));
    this.name = 'ApiError';
    this.status = status;
    this.info = info;
  }
}

/* ============================================================
   HTTP METHOD SHORTCUTS
   ============================================================ */

export const apiClient = {
  get: (path, options) => {
    if (inFlightGets.has(path)) return inFlightGets.get(path);
    const promise = request('GET', path, null, options).finally(() => inFlightGets.delete(path));
    inFlightGets.set(path, promise);
    return promise;
  },
  post: (path, body, options) => request('POST', path, body, options),
  put: (path, body, options) => request('PUT', path, body, options),
  delete: (path, options) => request('DELETE', path, null, options),
  upload: (path, formData, options) => request('POST', path, formData, options),
  API_BASE
};