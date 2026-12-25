import { useEffect, useMemo, useRef, useState } from 'react';
import { getLogs, getLogsStreamUrl } from '../../services/statusApi';

const LOG_PAGE_SIZE = 200;
const MAX_LOG_TAIL = 2000;

function detectLevel(line) {
  if (!line) return 'INFO';
  if (/\bERROR\b|\bFATAL\b|\bException\b/i.test(line)) return 'ERROR';
  if (/\bWARN\b|\bWARNING\b/i.test(line)) return 'WARN';
  return 'INFO';
}

function normalizeLogEntry(entry) {
  if (typeof entry === 'string') {
    return { level: detectLevel(entry), line: entry };
  }
  const line = entry?.line || entry?.message || JSON.stringify(entry);
  return {
    level: (entry?.level || detectLevel(line)).toUpperCase(),
    line,
  };
}

/**
 * Slide-over dark terminal drawer (#0F172A) with live SSE log streaming,
 * level filtering, text search, Pause/Resume, and Copy.
 */
export const StatusLogsDrawer = ({ service, isOpen, onClose, onRestart }) => {
  const [logs, setLogs] = useState([]);
  const [levelFilter, setLevelFilter] = useState('ALL');
  const [search, setSearch] = useState('');
  const [paused, setPaused] = useState(false);
  const [copied, setCopied] = useState(false);
  const [tailLimit, setTailLimit] = useState(LOG_PAGE_SIZE);
  const [loadingOlder, setLoadingOlder] = useState(false);
  const [hasMoreLogs, setHasMoreLogs] = useState(true);
  const [loading, setLoading] = useState(false);
  const [restarting, setRestarting] = useState(false);

  const pausedRef = useRef(paused);
  pausedRef.current = paused;
  const terminalRef = useRef(null);

  useEffect(() => {
    if (!isOpen) return undefined;
    const prev = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    return () => {
      document.body.style.overflow = prev;
    };
  }, [isOpen]);

  useEffect(() => {
    if (!isOpen || !service?.name) return undefined;
    let active = true;
    setLogs([]);
    setLoading(true);
    setPaused(false);
    getLogs(service.name, LOG_PAGE_SIZE)
      .then((res) => {
        if (!active) return;
        const list = Array.isArray(res) ? res : res?.logs || res?.data || [];
        setLogs(list.map(normalizeLogEntry));
      })
      .catch(() => {})
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => { active = false; };
  }, [isOpen, service?.name]);

  useEffect(() => {
    if (!isOpen || !service?.name) return undefined;
    let active = true;
    let eventSource = null;

    getLogs(service.name, LOG_PAGE_SIZE)
      .then((data) => {
        if (!active) return;
        const lines = Array.isArray(data) ? data : data?.logs || [];
        setLogs(lines.map(normalizeLogEntry));
      })
      .catch(() => {
        // Initial fetch failure is non-fatal; SSE stream may still connect
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    if (typeof EventSource !== 'undefined') {
      const connectStream = (useFallback = false) => {
        const url = getLogsStreamUrl(service.name, useFallback);
        const es = new EventSource(url);
        const handleLogEvent = (event) => {
          if (!active || pausedRef.current) return;
          try {
            const parsed = JSON.parse(event.data);
            setLogs((prev) => [...prev.slice(-499), normalizeLogEntry(parsed)]);
          } catch {
            setLogs((prev) => [...prev.slice(-499), normalizeLogEntry(event.data)]);
          }
        };
        if (typeof es.addEventListener === 'function') {
          es.addEventListener('log', handleLogEvent);
        }
        es.onmessage = handleLogEvent;
        es.onerror = () => {
          es.close();
          if (active && !useFallback) {
            eventSource = connectStream(true);
          }
        };
        return es;
      };

      eventSource = connectStream(false);
    }

    return () => {
      active = false;
      if (eventSource) eventSource.close();
    };
  }, [isOpen, service?.name, service?.status]);

  const filteredLogs = useMemo(() => {
    const q = search.trim().toLowerCase();
    return logs.filter((item) => {
      if (levelFilter !== 'ALL' && item.level !== levelFilter) return false;
      if (q && !item.line.toLowerCase().includes(q)) return false;
      return true;
    });
  }, [logs, levelFilter, search]);

  useEffect(() => {
    if (!paused && terminalRef.current) {
      terminalRef.current.scrollTop = terminalRef.current.scrollHeight;
    }
  }, [filteredLogs, paused]);

  if (!isOpen || !service) return null;

  const handleScroll = async () => {
    const el = terminalRef.current;
    if (!el || loadingOlder || !hasMoreLogs || !service?.name || el.scrollTop > 10 || tailLimit >= MAX_LOG_TAIL) return;
    const nextTail = Math.min(tailLimit + LOG_PAGE_SIZE, MAX_LOG_TAIL);
    const prevHeight = el.scrollHeight;
    setLoadingOlder(true);
    setPaused(true);
    try {
      const data = await getLogs(service.name, nextTail);
      const older = Array.isArray(data?.logs) ? data.logs : [];
      if (older.length > logs.length) {
        setLogs(older);
        setTailLimit(nextTail);
        requestAnimationFrame(() => {
          if (terminalRef.current) {
            terminalRef.current.scrollTop = terminalRef.current.scrollHeight - prevHeight;
          }
        });
      } else {
        setHasMoreLogs(false);
      }
    } catch {
      // Ignore transient log fetch errors
    } finally {
      setLoadingOlder(false);
    }
  };

  const handleCopy = async () => {
    const text = filteredLogs.map((l) => l.line).join('\n');
    try {
      await navigator.clipboard.writeText(text);
      setCopied(true);
      setTimeout(() => setCopied(false), 1500);
    } catch {
      // Ignore clipboard errors in restricted environments
    }
  };

  const levelColor = (level) => {
    if (level === 'ERROR') return 'text-rose-400';
    if (level === 'WARN') return 'text-amber-300';
    return 'text-slate-300';
  };

  return (
    <div
      data-testid="status-logs-drawer"
      className="fixed inset-0 z-50 flex justify-end bg-slate-900/45"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose?.();
      }}
    >
      <div className="w-full max-w-[800px] bg-white h-full flex flex-col shadow-2xl">
        <div className="px-5 py-4 border-b border-slate-200 bg-slate-50 flex items-center justify-between gap-3">
          <div>
            <div className="flex items-center gap-2.5 flex-wrap">
              <div className="text-[15px] font-bold text-slate-900 font-mono">
                {service.name} — Logs
              </div>
              {service.status && (
                <span className={`inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[11px] font-semibold border ${
                  service.status === 'running' ? 'bg-emerald-50 text-emerald-700 border-emerald-200' :
                  service.status === 'started' ? 'bg-teal-50 text-teal-700 border-teal-200' :
                  service.status === 'starting' ? 'bg-amber-50 text-amber-700 border-amber-200' :
                  service.status === 'crashed' ? 'bg-rose-50 text-rose-700 border-rose-200' :
                  'bg-slate-100 text-slate-600 border-slate-300'
                }`}>
                  {service.status.charAt(0).toUpperCase() + service.status.slice(1)}
                </span>
              )}
            </div>
            <div className="text-[11px] text-slate-500">
              Live container output {service.port ? `· Port ${service.port}` : ''}
            </div>
          </div>
          <div className="flex items-center gap-2">
            {['crashed', 'stopped'].includes((service.status || '').toLowerCase()) && onRestart && (
              <button
                type="button"
                disabled={restarting}
                onClick={async () => {
                  setRestarting(true);
                  try {
                    await onRestart(service.name);
                  } finally {
                    setRestarting(false);
                  }
                }}
                className="px-3 py-1.5 rounded-lg text-xs font-semibold bg-indigo-600 hover:bg-indigo-700 text-white shadow-xs disabled:opacity-60 inline-flex items-center gap-1.5 transition cursor-pointer"
              >
                <i className={`fa-solid fa-rotate-right text-[11px] ${restarting ? 'fa-spin' : ''}`} />
                <span>{restarting ? 'Restarting...' : 'Restart'}</span>
              </button>
            )}
            <button
              type="button"
              onClick={onClose}
              className="px-2.5 py-1 rounded-lg text-[11px] font-semibold border border-slate-300 bg-white text-slate-700 hover:border-indigo-600 hover:text-indigo-600 cursor-pointer"
            >
              ✕ Close
            </button>
          </div>
        </div>

        <div className="px-5 py-2.5 border-b border-slate-200 bg-white flex items-center justify-between gap-2.5 flex-wrap">
          <div className="flex items-center gap-2">
            <select
              aria-label="Log level filter"
              value={levelFilter}
              onChange={(e) => setLevelFilter(e.target.value)}
              className="text-xs px-2 py-1.5 border border-slate-300 rounded-md bg-white text-slate-700"
            >
              <option value="ALL">All Levels</option>
              <option value="INFO">INFO</option>
              <option value="WARN">WARN</option>
              <option value="ERROR">ERROR</option>
            </select>
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Filter log lines..."
              className="text-xs px-2.5 py-1.5 border border-slate-300 rounded-md w-52 outline-none focus:border-indigo-600"
            />
          </div>
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={handleCopy}
              className="px-2.5 py-1 rounded-lg text-[11px] font-semibold border border-slate-300 bg-white text-slate-700 hover:border-indigo-600 hover:text-indigo-600 cursor-pointer"
            >
              {copied ? 'Copied!' : 'Copy'}
            </button>
            <button
              type="button"
              onClick={() => setPaused((p) => !p)}
              className="px-2.5 py-1 rounded-lg text-[11px] font-semibold border border-slate-300 bg-white text-slate-700 hover:border-indigo-600 hover:text-indigo-600 cursor-pointer"
            >
              {paused ? '▶ Resume' : '⏸ Pause'}
            </button>
          </div>
        </div>

        <div
          ref={terminalRef}
          onScroll={handleScroll}
          className="flex-1 bg-[#0F172A] text-slate-200 p-4 font-mono text-[11.5px] leading-relaxed overflow-y-auto"
        >
          {loading && logs.length === 0 ? (
            <div className="text-slate-400">Loading logs...</div>
          ) : filteredLogs.length === 0 ? (
            <div className="text-slate-400">No log lines match the current filter.</div>
          ) : (
            filteredLogs.map((entry, idx) => (
              <div key={idx} className={`whitespace-pre-wrap break-all ${levelColor(entry.level)}`}>
                {entry.line}
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  );
};

export default StatusLogsDrawer;
