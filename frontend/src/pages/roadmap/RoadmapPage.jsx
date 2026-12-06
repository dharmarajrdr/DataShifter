import React from 'react';
import {
  DELIVERED_FEATURES,
  PLANNED_FEATURES,
  ROADMAP_META,
} from './roadmapData';

const RoadmapPage = () => {
  const deliveredCount = DELIVERED_FEATURES.length;
  const plannedCount = PLANNED_FEATURES.length;
  const totalCount = deliveredCount + plannedCount;
  const completionPct = totalCount > 0 ? Math.round((deliveredCount / totalCount) * 100) : 0;

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900">
      <div className="max-w-4xl mx-auto px-6 py-10 space-y-8">
        {/* Header */}
        <header className="bg-white border border-slate-200 rounded-2xl p-8 shadow-xs">
          <div className="flex flex-wrap items-center justify-between gap-6">
            <div className="space-y-2 max-w-xl">
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                {ROADMAP_META.title}
              </h1>
              <p className="text-sm text-slate-600 leading-relaxed">
                {ROADMAP_META.subtitle}
              </p>
              {ROADMAP_META.timeframe && (
                <div className="pt-1 inline-flex items-center gap-1.5 text-xs font-medium text-slate-500">
                  <i className="fa-regular fa-calendar text-[11px]" aria-hidden="true" />
                  <span>Delivered: {ROADMAP_META.timeframe}</span>
                </div>
              )}
            </div>

            <div className="bg-slate-50 border border-slate-200 rounded-xl px-5 py-4 min-w-[220px]">
              <div className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                Platform Progress
              </div>
              <div className="mt-1 flex items-baseline gap-2">
                <span className="text-3xl font-bold text-slate-900">{deliveredCount}</span>
                <span className="text-sm text-slate-500">of {totalCount} capabilities</span>
              </div>
              <div className="mt-2.5 w-full h-2 bg-slate-200 rounded-full overflow-hidden">
                <div
                  className="h-full bg-indigo-600 rounded-full transition-all"
                  style={{ width: `${completionPct}%` }}
                />
              </div>
              <div className="mt-1.5 text-[11px] text-slate-500">
                {deliveredCount} delivered · {plannedCount} planned ahead
              </div>
            </div>
          </div>
        </header>

        {/* Delivered List */}
        <section className="space-y-3">
          <div className="flex items-center justify-between">
            <div>
              <h2 className="text-lg font-bold text-slate-900">Completed Capabilities</h2>
              <p className="text-xs text-slate-500">
                Production-ready capabilities built and verified ({ROADMAP_META.timeframe})
              </p>
            </div>
            <span className="px-2.5 py-1 rounded-full bg-emerald-50 border border-emerald-200 text-emerald-700 text-xs font-semibold">
              {deliveredCount} Completed
            </span>
          </div>

          <div className="bg-white border border-slate-200 rounded-2xl divide-y divide-slate-100 shadow-2xs overflow-hidden">
            {DELIVERED_FEATURES.map((item) => (
              <div key={item.id} className="p-5 flex items-start gap-4">
                <div className="mt-0.5 w-6 h-6 rounded-full bg-emerald-50 border border-emerald-200 text-emerald-600 flex items-center justify-center shrink-0">
                  <i className="fa-solid fa-check text-[11px]" aria-hidden="true" />
                </div>
                <div className="flex-1 min-w-0 space-y-1">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <h3 className="text-sm font-semibold text-slate-900">{item.title}</h3>
                    <span className="text-[11px] font-semibold uppercase tracking-wider text-indigo-600">
                      {item.category}
                    </span>
                  </div>
                  <p className="text-xs text-slate-600 leading-relaxed">{item.description}</p>
                </div>
              </div>
            ))}
          </div>
        </section>

        {/* Release v1.0 Milestone Divider */}
        <div className="relative flex items-center py-2">
          <div className="flex-grow border-t border-indigo-200" />
          <span className="mx-4 inline-flex items-center gap-2 px-4 py-1.5 rounded-full bg-indigo-600 text-white text-xs font-semibold shadow-sm">
            <i className="fa-solid fa-rocket text-[11px]" aria-hidden="true" />
            Release {ROADMAP_META.version} ({ROADMAP_META.timeframe})
          </span>
          <div className="flex-grow border-t border-indigo-200" />
        </div>

        {/* Planned Ahead List */}
        <section className="space-y-3">
          <div className="flex items-center justify-between">
            <div>
              <h2 className="text-lg font-bold text-slate-900">Planned Ahead</h2>
              <p className="text-xs text-slate-500">
                Upcoming capabilities for scale, connectivity, and complex workloads
              </p>
            </div>
            <span className="px-2.5 py-1 rounded-full bg-amber-50 border border-amber-200 text-amber-700 text-xs font-semibold">
              {plannedCount} Upcoming
            </span>
          </div>

          <div className="bg-white border border-slate-200 rounded-2xl divide-y divide-slate-100 shadow-2xs overflow-hidden">
            {PLANNED_FEATURES.map((item) => (
              <div key={item.id} className="p-5 flex items-start gap-4">
                <div className="mt-0.5 w-6 h-6 rounded-full bg-amber-50 border border-amber-200 text-amber-600 flex items-center justify-center shrink-0">
                  <i className="fa-regular fa-clock text-[11px]" aria-hidden="true" />
                </div>
                <div className="flex-1 min-w-0 space-y-1">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <h3 className="text-sm font-semibold text-slate-900">{item.title}</h3>
                    <div className="flex items-center gap-2">
                      <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                        {item.category}
                      </span>
                      {item.horizon && (
                        <span className="px-2 py-0.5 rounded-full bg-slate-100 text-slate-700 text-[10px] font-semibold border border-slate-200">
                          {item.horizon}
                        </span>
                      )}
                    </div>
                  </div>
                  <p className="text-xs text-slate-600 leading-relaxed">{item.description}</p>
                </div>
              </div>
            ))}
          </div>
        </section>
      </div>
    </div>
  );
};

export default RoadmapPage;
