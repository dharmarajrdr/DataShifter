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
      <div className="max-w-6xl mx-auto px-6 py-10 space-y-10">
        {/* Header */}
        <header className="bg-white border border-slate-200 rounded-2xl p-8 shadow-xs">
          <div className="flex flex-wrap items-center justify-between gap-4">
            <div className="space-y-2 max-w-3xl">
              <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-indigo-50 border border-indigo-200 text-indigo-700 text-xs font-semibold">
                <i className="fa-solid fa-rocket text-[11px]" aria-hidden="true" />
                Release {ROADMAP_META.version}
              </span>
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                {ROADMAP_META.title}
              </h1>
              <p className="text-sm text-slate-600 leading-relaxed">
                {ROADMAP_META.subtitle}
              </p>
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

        {/* Delivered in v1 */}
        <section className="space-y-4">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2.5">
              <span className="w-7 h-7 rounded-lg bg-emerald-50 border border-emerald-200 text-emerald-600 flex items-center justify-center">
                <i className="fa-solid fa-check text-xs" aria-hidden="true" />
              </span>
              <div>
                <h2 className="text-lg font-bold text-slate-900">
                  Delivered in {ROADMAP_META.version}
                </h2>
                <p className="text-xs text-slate-500">
                  Production-ready capabilities built and verified
                </p>
              </div>
            </div>
            <span className="px-2.5 py-1 rounded-full bg-emerald-50 border border-emerald-200 text-emerald-700 text-xs font-semibold">
              {deliveredCount} Completed
            </span>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
            {DELIVERED_FEATURES.map((item) => (
              <div
                key={item.id}
                className="bg-white border border-slate-200 rounded-xl p-5 shadow-2xs flex flex-col justify-between gap-3"
              >
                <div className="space-y-2">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[11px] font-semibold uppercase tracking-wider text-indigo-600">
                      {item.category}
                    </span>
                    <span className="px-2 py-0.5 rounded-full bg-emerald-50 text-emerald-700 text-[10px] font-semibold border border-emerald-200">
                      {item.highlight || 'Delivered'}
                    </span>
                  </div>
                  <h3 className="text-sm font-semibold text-slate-900">{item.title}</h3>
                  <p className="text-xs text-slate-600 leading-relaxed">{item.description}</p>
                </div>
              </div>
            ))}
          </div>
        </section>

        {/* Planned Ahead */}
        <section className="space-y-4">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2.5">
              <span className="w-7 h-7 rounded-lg bg-amber-50 border border-amber-200 text-amber-600 flex items-center justify-center">
                <i className="fa-solid fa-compass text-xs" aria-hidden="true" />
              </span>
              <div>
                <h2 className="text-lg font-bold text-slate-900">Planned Ahead</h2>
                <p className="text-xs text-slate-500">
                  Upcoming capabilities for scale, connectivity, and complex workloads
                </p>
              </div>
            </div>
            <span className="px-2.5 py-1 rounded-full bg-amber-50 border border-amber-200 text-amber-700 text-xs font-semibold">
              {plannedCount} Upcoming
            </span>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
            {PLANNED_FEATURES.map((item) => (
              <div
                key={item.id}
                className="bg-white border border-slate-200 rounded-xl p-5 shadow-2xs flex flex-col justify-between gap-3"
              >
                <div className="space-y-2">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                      {item.category}
                    </span>
                    {item.horizon && (
                      <span className="px-2 py-0.5 rounded-full bg-slate-100 text-slate-700 text-[10px] font-semibold border border-slate-200">
                        {item.horizon}
                      </span>
                    )}
                  </div>
                  <h3 className="text-sm font-semibold text-slate-900">{item.title}</h3>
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
