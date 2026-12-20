import React from 'react';

/**
 * KPI summary cards for Total, Running, Started/Starting, Stopped, and Crashed services.
 */
export const StatusKpiGrid = ({ services = [] }) => {
  const total = services.length;
  const appCount = services.filter((s) => (s.group || 'app') === 'app').length;
  const infraCount = services.filter((s) => s.group === 'infra').length;

  const counts = services.reduce(
    (acc, s) => {
      const st = (s.status || '').toLowerCase();
      acc[st] = (acc[st] || 0) + 1;
      return acc;
    },
    { running: 0, started: 0, starting: 0, stopped: 0, crashed: 0 }
  );

  const startedOrStarting = counts.started + counts.starting;

  const cards = [
    {
      label: 'Total Services',
      value: total,
      foot: `${appCount} apps · ${infraCount} infra`,
      colorClass: 'text-slate-900',
    },
    {
      label: 'Running',
      value: counts.running,
      foot: 'Healthy & serving',
      colorClass: 'text-emerald-600',
    },
    {
      label: 'Started / Starting',
      value: startedOrStarting,
      foot: `${counts.started} started · ${counts.starting} starting`,
      colorClass: 'text-sky-600',
    },
    {
      label: 'Stopped',
      value: counts.stopped,
      foot: 'Exited cleanly (0)',
      colorClass: 'text-slate-600',
    },
    {
      label: 'Crashed',
      value: counts.crashed,
      foot: 'Needs attention',
      colorClass: 'text-rose-600',
    },
  ];

  return (
    <div className="grid grid-cols-2 lg:grid-cols-5 gap-3.5" data-testid="status-kpi-grid">
      {cards.map((card) => (
        <div
          key={card.label}
          className="bg-white border border-slate-200 rounded-xl p-4 shadow-sm"
        >
          <div className={`text-[11px] font-bold uppercase tracking-wider ${card.colorClass === 'text-slate-900' ? 'text-slate-500' : card.colorClass}`}>
            {card.label}
          </div>
          <div className={`text-[26px] font-extrabold mt-1.5 leading-tight ${card.colorClass}`}>
            {card.value}
          </div>
          <div className="text-[11px] text-slate-500 mt-1">{card.foot}</div>
        </div>
      ))}
    </div>
  );
};

export default StatusKpiGrid;
