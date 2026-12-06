import React, { useEffect, useState } from 'react';
import {
  CONTRIBUTORS_FALLBACK,
  DELIVERED_FEATURES,
  PLANNED_FEATURES,
  ROADMAP_META,
} from './roadmapData';

const RoadmapPage = () => {
  const [contributors, setContributors] = useState(CONTRIBUTORS_FALLBACK);

  useEffect(() => {
    if (!ROADMAP_META.githubRepo) return;
    let cancelled = false;
    fetch(`https://api.github.com/repos/${ROADMAP_META.githubRepo}/contributors`)
      .then((res) => (res.ok ? res.json() : Promise.reject()))
      .then((list) => {
        if (cancelled || !Array.isArray(list) || list.length === 0) return;
        setContributors(list);
      })
      .catch(() => {});
    return () => { cancelled = true; };
  }, []);

  const deliveredCount = DELIVERED_FEATURES.length;
  const plannedCount = PLANNED_FEATURES.length;
  const totalCount = deliveredCount + plannedCount;
  const completionPct = totalCount > 0 ? Math.round((deliveredCount / totalCount) * 100) : 0;

  // SVG radial progress ring
  const radius = 34;
  const circumference = 2 * Math.PI * radius;
  const strokeDashoffset = circumference - (completionPct / 100) * circumference;

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900 pb-[45vh]">
      <div className="w-[80%] max-w-7xl mx-auto px-6 py-10 space-y-8">
        {/* Header */}
        <header className="bg-white border border-slate-200 rounded-2xl p-8 shadow-xs">
          <div className="flex flex-wrap items-center justify-between gap-6">
            <div className="space-y-2 max-w-2xl">
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                {ROADMAP_META.title}
              </h1>
              <p className="text-sm text-slate-600 leading-relaxed">
                {ROADMAP_META.subtitle}
              </p>
              {ROADMAP_META.timeframe && (
                <div className="pt-1 inline-flex items-center gap-1.5 text-xs font-medium text-slate-500">
                  <i className="fa-regular fa-calendar text-[11px]" aria-hidden="true" />
                  <span>Active cycle: {ROADMAP_META.timeframe}</span>
                </div>
              )}
              <div className="pt-2 flex flex-wrap items-center gap-2.5">
                <span className="inline-flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                  <i className="fa-brands fa-github text-slate-600 text-xs" aria-hidden="true" />
                  Contributors
                </span>
                {contributors.map((c) => (
                  <a
                    key={c.login}
                    href={c.html_url}
                    target="_blank"
                    rel="noopener noreferrer"
                    title={c.login}
                    className="group inline-flex items-center gap-1.5 pr-2.5 pl-1 py-0.5 rounded-full bg-slate-50 border border-slate-200 hover:border-indigo-300 hover:bg-indigo-50/40 transition-all"
                  >
                    <img
                      src={c.avatar_url}
                      alt={c.login}
                      className="w-6 h-6 rounded-full object-cover border border-slate-200"
                    />
                    <span className="text-xs font-medium text-slate-700 group-hover:text-indigo-700">
                      {c.login}
                    </span>
                  </a>
                ))}
              </div>
            </div>

            <div className="flex items-center gap-5 bg-slate-50 border border-slate-200 rounded-2xl px-6 py-4">
              <div className="relative w-20 h-20 flex items-center justify-center shrink-0">
                <svg className="w-20 h-20 -rotate-90" viewBox="0 0 80 80" aria-hidden="true">
                  <circle
                    cx="40"
                    cy="40"
                    r={radius}
                    fill="none"
                    stroke="#E2E8F0"
                    strokeWidth="7"
                  />
                  <circle
                    cx="40"
                    cy="40"
                    r={radius}
                    fill="none"
                    stroke="#4F46E5"
                    strokeWidth="7"
                    strokeLinecap="round"
                    strokeDasharray={circumference}
                    strokeDashoffset={strokeDashoffset}
                  />
                </svg>
                <span className="absolute text-sm font-bold text-slate-900">
                  {completionPct}%
                </span>
              </div>

              <div>
                <div className="text-xs font-semibold uppercase tracking-wider text-slate-500">
                  Platform Progress
                </div>
                <div className="mt-0.5 text-lg font-bold text-slate-900">
                  {deliveredCount} of {totalCount}
                </div>
                <div className="text-xs text-slate-500">
                  {deliveredCount} completed · {plannedCount} upcoming
                </div>
              </div>
            </div>
          </div>
        </header>

        {/* Completed List */}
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

          <div className="space-y-3">
            {DELIVERED_FEATURES.map((item) => (
              <div
                key={item.id}
                className="bg-white border border-slate-200 rounded-xl p-5 flex items-start gap-4 shadow-2xs"
              >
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
            {ROADMAP_META.confidentialNote && (
              <div className="bg-slate-50/80 border border-dashed border-slate-300 rounded-xl p-5 flex items-center gap-4">
                <div className="w-6 h-6 rounded-full bg-slate-200/80 text-slate-600 flex items-center justify-center shrink-0">
                  <i className="fa-solid fa-lock text-[11px]" aria-hidden="true" />
                </div>
                <p className="text-xs font-medium text-slate-600">
                  {ROADMAP_META.confidentialNote}
                </p>
              </div>
            )}
          </div>
        </section>

        {/* Release Milestone Divider */}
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

          <div className="space-y-3">
            {PLANNED_FEATURES.map((item) => (
              <div
                key={item.id}
                className="bg-white border border-slate-200 rounded-xl p-5 flex items-start gap-4 shadow-2xs"
              >
                <div className="mt-0.5 w-6 h-6 rounded-full bg-amber-50 border border-amber-200 text-amber-600 flex items-center justify-center shrink-0">
                  <i className="fa-regular fa-clock text-[11px]" aria-hidden="true" />
                </div>
                <div className="flex-1 min-w-0 space-y-1">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <h3 className="text-sm font-semibold text-slate-900">{item.title}</h3>
                    <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                      {item.category}
                    </span>
                  </div>
                  <p className="text-xs text-slate-600 leading-relaxed">{item.description}</p>
                </div>
              </div>
            ))}
            {ROADMAP_META.confidentialNote && (
              <div className="bg-slate-50/80 border border-dashed border-slate-300 rounded-xl p-5 flex items-center gap-4">
                <div className="w-6 h-6 rounded-full bg-slate-200/80 text-slate-600 flex items-center justify-center shrink-0">
                  <i className="fa-solid fa-lock text-[11px]" aria-hidden="true" />
                </div>
                <p className="text-xs font-medium text-slate-600">
                  {ROADMAP_META.confidentialNote}
                </p>
              </div>
            )}
          </div>
        </section>
      </div>
    </div>
  );
};

export default RoadmapPage;
