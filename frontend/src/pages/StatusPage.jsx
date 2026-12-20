import { useCallback, useEffect, useMemo, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { StatusKpiGrid } from '../components/status/StatusKpiGrid';
import { StatusLogsDrawer } from '../components/status/StatusLogsDrawer';
import { StatusServiceCard } from '../components/status/StatusServiceCard';
import { useNotification } from '../contexts/NotificationContext';
import ErrorPage from './ErrorPage';
import { getServices, getServicesStreamUrl, restartService } from '../services/statusApi';

const FILTER_OPTIONS = [
  { key: 'all', label: 'All' },
  { key: 'running', label: 'Running' },
  { key: 'started', label: 'Started' },
  { key: 'starting', label: 'Starting' },
  { key: 'stopped', label: 'Stopped' },
  { key: 'crashed', label: 'Crashed' },
];

export const StatusPage = () => {
  const notification = useNotification();
  const [services, setServices] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [activeFilter, setActiveFilter] = useState('all');
  const [search, setSearch] = useState('');
  const [searchParams, setSearchParams] = useSearchParams();
  const selectedServiceName = searchParams.get('service');
  const selectedService = useMemo(
    () => (selectedServiceName ? services.find((s) => s.name === selectedServiceName) || { name: selectedServiceName, status: 'running' } : null),
    [services, selectedServiceName]
  );
  const setSelectedService = useCallback(
    (svc) => setSearchParams(svc ? { service: svc.name } : {}, { replace: true }),
    [setSearchParams]
  );

  const fetchServices = useCallback(async () => {
    try {
      setLoading(true);
      setError(null);
      const data = await getServices();
      const list = Array.isArray(data) ? data : data?.services || [];
      setServices(list);
    } catch (err) {
      setError(err?.message || 'Failed to load service status');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchServices();

    if (typeof EventSource === 'undefined') return undefined;

    let active = true;
    let eventSource = null;

    const connectStream = (useFallback = false) => {
      const es = new EventSource(getServicesStreamUrl(useFallback));
      const handleServicesEvent = (event) => {
        if (!active) return;
        try {
          const parsed = JSON.parse(event.data);
          const list = Array.isArray(parsed) ? parsed : parsed?.services;
          if (Array.isArray(list)) {
            setServices(list);
          }
        } catch {
          // Ignore malformed SSE frames
        }
      };
      if (typeof es.addEventListener === 'function') {
        es.addEventListener('services', handleServicesEvent);
      }
      es.onmessage = handleServicesEvent;
      es.onerror = () => {
        es.close();
        if (active && !useFallback) {
          eventSource = connectStream(true);
        }
      };
      return es;
    };

    eventSource = connectStream(false);

    return () => {
      active = false;
      if (eventSource) eventSource.close();
    };
  }, [fetchServices]);

  const filteredServices = useMemo(() => {
    const q = search.trim().toLowerCase();
    return services.filter((s) => {
      const status = (s.status || '').toLowerCase();
      if (activeFilter !== 'all' && status !== activeFilter) return false;
      if (q && !(s.name || '').toLowerCase().includes(q)) return false;
      return true;
    });
  }, [services, activeFilter, search]);

  const appServices = useMemo(
    () => filteredServices.filter((s) => (s.group || 'app') === 'app'),
    [filteredServices]
  );

  const infraServices = useMemo(
    () => filteredServices.filter((s) => s.group === 'infra'),
    [filteredServices]
  );

  const crashedServices = useMemo(
    () => services.filter((s) => (s.status || '').toLowerCase() === 'crashed'),
    [services]
  );
  const stoppedServices = useMemo(
    () => services.filter((s) => (s.status || '').toLowerCase() === 'stopped'),
    [services]
  );
  const startingServices = useMemo(
    () => services.filter((s) => (s.status || '').toLowerCase() === 'starting'),
    [services]
  );
  const operationalCount = useMemo(
    () =>
      services.filter((s) => {
        const st = (s.status || '').toLowerCase();
        return st === 'running' || st === 'started';
      }).length,
    [services]
  );

  const handleRestartService = useCallback(
    async (name) => {
      try {
        setError(null);
        await restartService(name);
        notification?.success?.(`Restarting ${name}...`);
        await fetchServices();
      } catch (err) {
        const msg = err?.message || `Failed to restart ${name}`;
        setError(msg);
        notification?.error?.(msg);
      }
    },
    [fetchServices]
  );

  const activeSelectedService = useMemo(() => {
    if (!selectedService) return null;
    return services.find((s) => s.name === selectedService.name) || selectedService;
  }, [services, selectedService]);

  const hasDegradation =
    crashedServices.length > 0 || stoppedServices.length > 0 || startingServices.length > 0;

  return (
    <div className="min-h-screen bg-[#F8FAFC] text-[#0F172A]">
      <header className="bg-white border-b border-slate-200 px-6 py-3.5 flex items-center justify-between sticky top-0 z-20">
        <div className="flex items-center gap-3">
          <div>
            <h1 className="text-base font-bold text-slate-900">System Status &amp; Observability</h1>
            <p className="text-xs text-slate-500">
              Live microservice health, resource telemetry, and container logs
            </p>
          </div>
        </div>
        <div className="flex items-center gap-2.5">
          <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-semibold bg-emerald-50 text-emerald-700 border border-emerald-200">
            <span className="w-2 h-2 rounded-full bg-emerald-500 animate-pulse" />
            Live Stream
          </span>
          <button
            type="button"
            onClick={fetchServices}
            className="px-3 py-1.5 rounded-lg text-xs font-semibold border border-slate-300 bg-white text-slate-700 hover:border-indigo-600 hover:text-indigo-600 hover:bg-indigo-50 transition-colors cursor-pointer"
          >
            ↻ Refresh
          </button>
        </div>
      </header>

      <main className="max-w-7xl mx-auto p-6 flex flex-col gap-5">
        {error && services.length === 0 && !loading ? (
          <ErrorPage
            status={503}
            title="Status Service Unavailable"
            description="Unable to connect to the Status Service. Please check if the service is running and try again."
            details={error}
            onRetry={fetchServices}
          />
        ) : loading && services.length === 0 ? (
          <div data-testid="status-skeleton" className="flex flex-col gap-5 animate-pulse">
            <div className="h-16 bg-slate-200/80 rounded-xl border border-slate-200" />
            <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-5 gap-3">
              {Array.from({ length: 5 }).map((_, i) => (
                <div key={i} className="h-24 bg-slate-200/80 rounded-xl border border-slate-200" />
              ))}
            </div>
            <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-3.5">
              {Array.from({ length: 6 }).map((_, i) => (
                <div key={i} className="h-36 bg-slate-200/80 rounded-xl border border-slate-200" />
              ))}
            </div>
          </div>
        ) : (
          <>
            {error && (
              <div className="bg-rose-50 border border-rose-200 text-rose-800 rounded-xl px-4 py-3 text-xs font-medium">
                {error}
              </div>
            )}

        {services.length > 0 && (
          <div
            data-testid="health-banner"
            className={`px-4 py-3.5 border border-l-4 flex items-center justify-between flex-wrap gap-3 ${
              hasDegradation
                ? 'bg-gradient-to-r from-amber-50 to-white border-amber-200 border-l-amber-600'
                : 'bg-gradient-to-r from-emerald-50 to-white border-emerald-200 border-l-emerald-600'
            }`}
          >
            <div>
              <div
                className={`text-sm font-bold ${
                  hasDegradation ? 'text-amber-900' : 'text-emerald-900'
                }`}
              >
                {hasDegradation
                  ? `⚠ Partial Degradation — ${operationalCount} of ${services.length} services operational`
                  : (() => {
                      const runningCount = services.filter((s) => (s.status || '').toLowerCase() === 'running').length;
                      const startedCount = services.filter((s) => (s.status || '').toLowerCase() === 'started').length;
                      return `✓ All Systems Operational — ${runningCount} of ${services.length} services running${startedCount > 0 ? ` (${startedCount} started)` : ''}`;
                    })()}
              </div>
              {hasDegradation && (
                <div className="text-xs text-amber-700 mt-0.5">
                  {[
                    crashedServices.length > 0 &&
                      `${crashedServices.length} crashed (${crashedServices.map((s) => s.name).join(', ')})`,
                    stoppedServices.length > 0 &&
                      `${stoppedServices.length} stopped (${stoppedServices.map((s) => s.name).join(', ')})`,
                    startingServices.length > 0 &&
                      `${startingServices.length} starting (${startingServices.map((s) => s.name).join(', ')})`,
                  ]
                    .filter(Boolean)
                    .join(' · ')}
                </div>
              )}
            </div>
            {crashedServices.length > 0 && (
              <button
                type="button"
                onClick={() => setSelectedService(crashedServices[0])}
                className="px-2.5 py-1 rounded-lg text-[11px] font-semibold border border-slate-300 bg-white text-slate-700 hover:border-indigo-600 hover:text-indigo-600 cursor-pointer"
              >
                Inspect Crashed Logs →
              </button>
            )}
          </div>
        )}

        <StatusKpiGrid services={services} />

        <div className="bg-white border border-slate-200 rounded-xl px-3.5 py-3 flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap gap-1.5">
            {FILTER_OPTIONS.map((opt) => {
              const isActive = activeFilter === opt.key;
              const label = opt.key === 'all' ? `All (${services.length})` : opt.label;
              return (
                <button
                  key={opt.key}
                  type="button"
                  onClick={() => setActiveFilter(opt.key)}
                  className={`px-3 py-1.5 rounded-lg text-xs font-semibold cursor-pointer transition-colors ${
                    isActive
                      ? 'bg-indigo-600 text-white'
                      : 'bg-slate-100 text-slate-700 hover:bg-slate-200'
                  }`}
                >
                  {label}
                </button>
              );
            })}
          </div>
          <input
            type="text"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search microservice..."
            className="w-56 px-3 py-1.5 text-xs border border-slate-300 rounded-lg outline-none focus:border-indigo-600"
          />
        </div>

        {loading && services.length === 0 ? (
          <div className="text-sm text-slate-500 py-8 text-center">Loading system status...</div>
        ) : (
          <>
            <section>
              <div className="text-xs font-bold uppercase tracking-wider text-slate-500 mb-2.5 flex items-center justify-between">
                <span>Core Microservices</span>
                <span>{appServices.length} services</span>
              </div>
              {appServices.length === 0 ? (
                <div className="text-xs text-slate-400 py-4">No matching microservices.</div>
              ) : (
                <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 gap-3.5">
                  {appServices.map((svc) => (
                    <StatusServiceCard
                      key={svc.name}
                      service={svc}
                      onViewLogs={setSelectedService}
                    />
                  ))}
                </div>
              )}
            </section>

            <section>
              <div className="text-xs font-bold uppercase tracking-wider text-slate-500 mb-2.5 flex items-center justify-between">
                <span>Infrastructure &amp; Data Stores</span>
                <span>{infraServices.length} services</span>
              </div>
              {infraServices.length === 0 ? (
                <div className="text-xs text-slate-400 py-4">No matching infrastructure services.</div>
              ) : (
                <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 gap-3.5">
                  {infraServices.map((svc) => (
                    <StatusServiceCard
                      key={svc.name}
                      service={svc}
                      onViewLogs={setSelectedService}
                    />
                  ))}
                </div>
              )}
            </section>
          </>
        )}
          </>
        )}
      </main>

      <StatusLogsDrawer
        service={activeSelectedService}
        isOpen={Boolean(activeSelectedService)}
        onClose={() => setSelectedService(null)}
        onRestart={
          typeof window !== 'undefined' && window.localStorage?.getItem('ds_access_token')
            ? handleRestartService
            : undefined
        }
      />
    </div>
  );
};

export default StatusPage;
