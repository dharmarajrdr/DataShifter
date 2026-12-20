import React from 'react';

const STATUS_STYLES = {
  running: {
    dot: 'bg-emerald-500 animate-pulse',
    badge: 'bg-emerald-50 text-emerald-700 border-emerald-200',
    label: 'Running',
  },
  started: {
    dot: 'bg-teal-600',
    badge: 'bg-teal-50 text-teal-700 border-teal-200',
    label: 'Started',
  },
  starting: {
    dot: 'bg-amber-600 animate-pulse',
    badge: 'bg-amber-50 text-amber-700 border-amber-200',
    label: 'Starting',
  },
  stopped: {
    dot: 'bg-slate-400',
    badge: 'bg-slate-100 text-slate-600 border-slate-300',
    label: 'Stopped',
  },
  crashed: {
    dot: 'bg-rose-600',
    badge: 'bg-rose-50 text-rose-700 border-rose-200',
    label: 'Crashed',
  },
};

/**
 * Individual microservice / infrastructure status card.
 */
export const StatusServiceCard = ({ service, onViewLogs }) => {
  const statusKey = (service.status || 'stopped').toLowerCase();
  const style = STATUS_STYLES[statusKey] || STATUS_STYLES.stopped;
  const isCrashed = statusKey === 'crashed';

  return (
    <div
      data-testid={`service-card-${service.name}`}
      className={`rounded-xl p-4 flex flex-col gap-3 transition-all shadow-sm border ${
        isCrashed
          ? 'border-rose-200 bg-[#FFFBFB] hover:border-rose-300'
          : 'border-slate-200 bg-white hover:border-indigo-400 hover:shadow-md'
      }`}
    >
      <div className="flex items-start justify-between gap-2">
        <div className="min-w-0">
          <div className="flex items-center gap-2 font-bold text-[13px] text-slate-900">
            <span className={`w-2 h-2 rounded-full shrink-0 ${style.dot}`} />
            <span className="font-mono truncate">{service.name}</span>
          </div>
          <div className="flex items-center gap-2 mt-1.5 flex-wrap">
            <span className={`inline-block px-2.5 py-0.5 rounded-full text-[11px] font-semibold border shrink-0 ${style.badge}`}>
              {style.label}
            </span>
            <span className="text-[11px] text-slate-500 font-mono truncate">
              {service.port ? `Port ${service.port}` : 'No port'} · {service.uptime || '—'}
            </span>
          </div>
        </div>
      </div>

      <div className="flex items-center justify-end pt-2.5 border-t border-slate-100">
        <button
          type="button"
          onClick={() => onViewLogs?.(service)}
          className="px-2.5 py-1 rounded-lg text-[11px] font-semibold border border-slate-300 bg-white text-slate-700 hover:border-indigo-600 hover:text-indigo-600 hover:bg-indigo-50 transition-colors cursor-pointer"
        >
          Inspect
        </button>
      </div>
    </div>
  );
};

export default StatusServiceCard;
