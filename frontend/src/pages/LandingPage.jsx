import { Link } from 'react-router-dom';
import { useAuth } from '../contexts/AuthContext';

// TODO: Replace with live API stats once backend endpoint is available
const PLATFORM_STATS = [
  { label: 'Organizations', value: '140+' },
  { label: 'Active Users', value: '1,280+' },
  { label: 'Rows Migrated', value: '48.6M+' },
  { label: 'Uptime SLA', value: '99.98%' },
];

const WORKFLOW_STEPS = [
  {
    step: '01',
    title: 'Connect & Inspect',
    desc: 'Register Oracle, PostgreSQL, or Google Cloud Spanner connections and inspect live table schemas in seconds.',
  },
  {
    step: '02',
    title: 'Map & Validate',
    desc: 'Align source and target columns visually, attach SQL filters or UDFs, and validate type compatibility before running.',
  },
  {
    step: '03',
    title: 'Execute & Monitor',
    desc: 'Stream chunked writes with checkpoint recovery, real-time SSE progress, and structured error diagnostics.',
  },
];

const CAPABILITIES = [
  {
    title: 'Multi-Engine Connectors',
    desc: 'Native readers and writers for Oracle, PostgreSQL, and Google Cloud Spanner with pluggable marketplace adapters.',
    icon: (
      <svg className="w-5 h-5" viewBox="0 0 20 20" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round">
        <ellipse cx="10" cy="5" rx="6" ry="2.5" />
        <path d="M4 5v5c0 1.38 2.69 2.5 6 2.5s6-1.12 6-2.5V5" />
        <path d="M4 10v5c0 1.38 2.69 2.5 6 2.5s6-1.12 6-2.5v-5" />
      </svg>
    ),
  },
  {
    title: 'Visual Column Mapping',
    desc: 'Drag-and-drop schema mapping with auto-map, column alignment, type validation, and inline transformations.',
    icon: (
      <svg className="w-5 h-5" viewBox="0 0 20 20" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round">
        <rect x="2.5" y="4" width="5" height="12" rx="1.5" />
        <rect x="12.5" y="4" width="5" height="12" rx="1.5" />
        <path d="M7.5 7.5h5M7.5 12.5h5" />
      </svg>
    ),
  },
  {
    title: 'Live Telemetry & Errors',
    desc: 'Real-time SSE progress tracking, in-flight record inspection, and structured stack-trace diagnostics.',
    icon: (
      <svg className="w-5 h-5" viewBox="0 0 20 20" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round">
        <path d="M2.5 11h3l2-5 3 8 2-4h5" />
      </svg>
    ),
  },
  {
    title: 'Workflow Orchestration',
    desc: 'Chain dependent pipelines into DAG workflows with ordered execution, pause/resume, and checkpoint recovery.',
    icon: (
      <svg className="w-5 h-5" viewBox="0 0 20 20" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round">
        <rect x="2.5" y="7.5" width="4" height="5" rx="1" />
        <rect x="13.5" y="3.5" width="4" height="5" rx="1" />
        <rect x="13.5" y="11.5" width="4" height="5" rx="1" />
        <path d="M6.5 10h3.5m0 0V6h3.5m-3.5 4v4h3.5" />
      </svg>
    ),
  },
  {
    title: 'Custom UDFs & Filters',
    desc: 'Filter source rows with SQL predicates and apply reusable JavaScript/Java user-defined functions per column.',
    icon: (
      <svg className="w-5 h-5" viewBox="0 0 20 20" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round">
        <path d="M7 6l-3.5 4L7 14M13 6l3.5 4L13 14M11 4.5l-2 11" />
      </svg>
    ),
  },
  {
    title: 'AI-Assisted Setup',
    desc: 'Generate mappings, diagnose pipeline failures, and inspect schemas faster with built-in AI assistance.',
    icon: (
      <svg className="w-5 h-5" viewBox="0 0 20 20" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round">
        <path d="M10 2.5l1.6 4.4 4.4 1.6-4.4 1.6L10 14.5l-1.6-4.4L4 8.5l4.4-1.6L10 2.5z" />
      </svg>
    ),
  },
];

const btnBase =
  'inline-flex items-center justify-center gap-2 min-h-[40px] px-4 py-2 text-sm font-medium rounded-lg ' +
  'transition-[transform,background-color,border-color,box-shadow] duration-150 ease-out active:scale-[0.96]';

export const LandingPage = () => {
  const { isAuthenticated } = useAuth();

  return (
    <div
      id="landing-page"
      className="min-h-screen bg-[#FAFAF9] text-slate-900 antialiased selection:bg-indigo-100 selection:text-indigo-900"
    >
      <style>{`
        @keyframes dsHeroEnter {
          from { opacity: 0; transform: translateY(10px); filter: blur(4px); }
          to { opacity: 1; transform: translateY(0); filter: blur(0); }
        }
        .ds-stagger {
          opacity: 0;
          animation: dsHeroEnter 420ms cubic-bezier(0.2, 0, 0, 1) forwards;
        }
        @media (prefers-reduced-motion: reduce) {
          .ds-stagger { opacity: 1; animation: none; }
        }
      `}</style>
      {/* Top Navigation */}
      <header className="sticky top-0 z-30 bg-[#FAFAF9]/85 backdrop-blur-md border-b border-slate-200/80">
        <div className="max-w-6xl mx-auto px-6 h-16 flex items-center justify-between">
          <Link to="/" className="flex items-center gap-2.5 group">
            <span className="w-8 h-8 rounded-lg bg-indigo-600 text-white flex items-center justify-center shadow-[0_1px_2px_rgba(79,70,229,0.3)]">
              <svg className="w-4 h-4" viewBox="0 0 16 16" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                <path d="M3 5h10M10 2l3 3-3 3M13 11H3M6 8l-3 3 3 3" />
              </svg>
            </span>
            <span className="text-base font-semibold tracking-tight text-slate-900">DataShifter</span>
          </Link>

          <nav className="flex items-center gap-2 sm:gap-3">
            <Link
              to="/docs"
              className="min-h-[40px] px-3 inline-flex items-center text-sm font-medium text-slate-600 hover:text-slate-900 transition-colors duration-150"
            >
              Docs
            </Link>
            <Link
              to="/roadmap"
              className="min-h-[40px] px-3 inline-flex items-center text-sm font-medium text-slate-600 hover:text-slate-900 transition-colors duration-150"
            >
              Roadmap
            </Link>

            {isAuthenticated ? (
              <Link
                to="/pipelines"
                id="btn-go-to-platform"
                className={`${btnBase} bg-indigo-600 text-white hover:bg-indigo-700 shadow-[0_1px_2px_rgba(79,70,229,0.25),0_4px_12px_rgba(79,70,229,0.18)]`}
              >
                Go to Platform
                <svg className="w-4 h-4" viewBox="0 0 16 16" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                  <path d="M3.5 8h9M9 4.5L12.5 8 9 11.5" />
                </svg>
              </Link>
            ) : (
              <>
                <Link
                  to="/login"
                  id="btn-landing-login"
                  className={`${btnBase} text-slate-700 bg-white border border-slate-200 hover:bg-slate-50 shadow-[0_1px_2px_rgba(0,0,0,0.04)]`}
                >
                  Log in
                </Link>
                <Link
                  to="/signup"
                  id="btn-landing-signup"
                  className={`${btnBase} bg-indigo-600 text-white hover:bg-indigo-700 shadow-[0_1px_2px_rgba(79,70,229,0.25),0_4px_12px_rgba(79,70,229,0.18)]`}
                >
                  Sign up
                </Link>
              </>
            )}
          </nav>
        </div>
      </header>

      {/* Hero Section */}
      <main>
        <section className="max-w-6xl mx-auto px-6 pt-20 pb-16 text-center">
          <div className="ds-stagger inline-flex items-center gap-2 px-3 py-1 rounded-full bg-indigo-50 border border-indigo-200/70 text-indigo-700 text-xs font-medium mb-6" style={{ animationDelay: '0ms' }}>
            <span className="w-1.5 h-1.5 rounded-full bg-indigo-600" />
            Oracle · PostgreSQL · Google Cloud Spanner
          </div>

          <h1 className="ds-stagger text-4xl sm:text-5xl font-bold tracking-tight text-slate-900 max-w-3xl mx-auto leading-[1.12] [text-wrap:balance]" style={{ animationDelay: '90ms' }}>
            Database &amp; cloud migrations, engineered for precision
          </h1>

          <p className="ds-stagger mt-5 text-base sm:text-lg text-slate-600 max-w-2xl mx-auto leading-relaxed [text-wrap:pretty]" style={{ animationDelay: '180ms' }}>
            Build, validate, and monitor high-throughput data pipelines with visual column mapping,
            checkpointed chunk execution, and real-time telemetry.
          </p>

          <div className="ds-stagger mt-8 flex flex-wrap items-center justify-center gap-3" style={{ animationDelay: '270ms' }}>
            {isAuthenticated ? (
              <Link
                to="/pipelines"
                className={`${btnBase} px-6 py-2.5 bg-indigo-600 text-white hover:bg-indigo-700 shadow-[0_1px_2px_rgba(79,70,229,0.25),0_8px_20px_rgba(79,70,229,0.2)]`}
              >
                Open Platform
                <svg className="w-4 h-4" viewBox="0 0 16 16" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                  <path d="M3.5 8h9M9 4.5L12.5 8 9 11.5" />
                </svg>
              </Link>
            ) : (
              <>
                <Link
                  to="/signup"
                  className={`${btnBase} px-6 py-2.5 bg-indigo-600 text-white hover:bg-indigo-700 shadow-[0_1px_2px_rgba(79,70,229,0.25),0_8px_20px_rgba(79,70,229,0.2)]`}
                >
                  Get Started
                  <svg className="w-4 h-4" viewBox="0 0 16 16" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                    <path d="M3.5 8h9M9 4.5L12.5 8 9 11.5" />
                  </svg>
                </Link>
                <Link
                  to="/login"
                  className={`${btnBase} px-6 py-2.5 text-slate-700 bg-white border border-slate-200 hover:bg-slate-50 shadow-[0_1px_2px_rgba(0,0,0,0.04)]`}
                >
                  Log in
                </Link>
              </>
            )}
          </div>

          {/* Elevated Pipeline Flow Preview Card (Concentric Radius: outer 16px, p-2 = 8px, inner 8px) */}
          <div className="ds-stagger mt-14 max-w-4xl mx-auto rounded-2xl bg-white p-2 border border-slate-200/80 shadow-[0_1px_2px_rgba(0,0,0,0.04),0_12px_32px_rgba(15,23,42,0.07)]" style={{ animationDelay: '360ms' }}>
            <div className="rounded-lg bg-slate-50/80 border border-slate-200/60 p-6 grid grid-cols-1 sm:grid-cols-3 gap-4 text-left">
              <div className="rounded-lg bg-white p-4 border border-slate-200/80 shadow-[0_1px_2px_rgba(0,0,0,0.03)]">
                <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">Source</div>
                <div className="mt-1 text-sm font-semibold text-slate-900">PostgreSQL / Oracle</div>
                <div className="mt-2 text-xs text-slate-500 tabular-nums">Chunked PK reads · SQL filters</div>
              </div>
              <div className="rounded-lg bg-white p-4 border border-indigo-200/80 shadow-[0_1px_2px_rgba(79,70,229,0.06)]">
                <div className="text-[11px] font-semibold uppercase tracking-wider text-indigo-600">Transform &amp; Map</div>
                <div className="mt-1 text-sm font-semibold text-slate-900">Visual Schema Board</div>
                <div className="mt-2 text-xs text-slate-500 tabular-nums">Auto-align · UDFs · Validation</div>
              </div>
              <div className="rounded-lg bg-white p-4 border border-slate-200/80 shadow-[0_1px_2px_rgba(0,0,0,0.03)]">
                <div className="text-[11px] font-semibold uppercase tracking-wider text-emerald-600">Target</div>
                <div className="mt-1 text-sm font-semibold text-slate-900">Google Cloud Spanner</div>
                <div className="mt-2 text-xs text-slate-500 tabular-nums">Batched mutations · Upsert/Insert</div>
              </div>
            </div>
          </div>
          {/* Platform Stats (tabular-nums) */}
          <div className="ds-stagger mt-10 max-w-4xl mx-auto grid grid-cols-2 sm:grid-cols-4 gap-4" style={{ animationDelay: '440ms' }}>
            {PLATFORM_STATS.map((stat) => (
              <div
                key={stat.label}
                className="rounded-xl bg-white px-4 py-4 border border-slate-200/80 shadow-[0_1px_2px_rgba(0,0,0,0.03)]"
              >
                <div className="text-2xl font-bold tracking-tight text-slate-900 tabular-nums">{stat.value}</div>
                <div className="mt-0.5 text-xs font-medium text-slate-500">{stat.label}</div>
              </div>
            ))}
          </div>
        </section>

        {/* How It Works */}
        <section className="max-w-6xl mx-auto px-6 py-14 border-t border-slate-200/70">
          <div className="max-w-xl mb-8">
            <h2 className="text-2xl font-bold tracking-tight text-slate-900 [text-wrap:balance]">
              From schema discovery to verified cutover
            </h2>
            <p className="mt-2 text-sm text-slate-600 [text-wrap:pretty]">
              A predictable three-step workflow built for zero-surprise database migrations.
            </p>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-3 gap-5">
            {WORKFLOW_STEPS.map((item) => (
              <div
                key={item.step}
                className="rounded-xl bg-white p-5 border border-slate-200/80 shadow-[0_1px_2px_rgba(0,0,0,0.03),0_4px_12px_rgba(15,23,42,0.03)]"
              >
                <span className="inline-block text-xs font-semibold text-indigo-600 tabular-nums">{item.step}</span>
                <h3 className="mt-1.5 text-sm font-semibold text-slate-900">{item.title}</h3>
                <p className="mt-1.5 text-xs text-slate-600 leading-relaxed [text-wrap:pretty]">{item.desc}</p>
              </div>
            ))}
          </div>
        </section>

        {/* Capabilities Grid */}
        <section className="max-w-6xl mx-auto px-6 py-16 border-t border-slate-200/70">
          <div className="max-w-xl mb-10">
            <h2 className="text-2xl font-bold tracking-tight text-slate-900 [text-wrap:balance]">
              Everything you need to migrate with confidence
            </h2>
            <p className="mt-2 text-sm text-slate-600 [text-wrap:pretty]">
              Designed for engineering teams moving mission-critical relational workloads.
            </p>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-5">
            {CAPABILITIES.map((cap) => (
              <div
                key={cap.title}
                className="rounded-xl bg-white p-5 border border-slate-200/80 shadow-[0_1px_2px_rgba(0,0,0,0.03),0_4px_12px_rgba(15,23,42,0.03)] hover:border-slate-300/90 transition-colors duration-150"
              >
                <div className="w-9 h-9 rounded-lg bg-indigo-50 text-indigo-600 flex items-center justify-center mb-3.5">
                  {cap.icon}
                </div>
                <h3 className="text-sm font-semibold text-slate-900">{cap.title}</h3>
                <p className="mt-1.5 text-xs text-slate-600 leading-relaxed [text-wrap:pretty]">{cap.desc}</p>
              </div>
            ))}
          </div>
          {/* Platform Stats (tabular-nums) */}
          <div className="ds-stagger mt-10 max-w-4xl mx-auto grid grid-cols-2 sm:grid-cols-4 gap-4" style={{ animationDelay: '440ms' }}>
            {PLATFORM_STATS.map((stat) => (
              <div
                key={stat.label}
                className="rounded-xl bg-white px-4 py-4 border border-slate-200/80 shadow-[0_1px_2px_rgba(0,0,0,0.03)]"
              >
                <div className="text-2xl font-bold tracking-tight text-slate-900 tabular-nums">{stat.value}</div>
                <div className="mt-0.5 text-xs font-medium text-slate-500">{stat.label}</div>
              </div>
            ))}
          </div>
        </section>

        {/* How It Works */}
        <section className="max-w-6xl mx-auto px-6 py-14 border-t border-slate-200/70">
          <div className="max-w-xl mb-8">
            <h2 className="text-2xl font-bold tracking-tight text-slate-900 [text-wrap:balance]">
              From schema discovery to verified cutover
            </h2>
            <p className="mt-2 text-sm text-slate-600 [text-wrap:pretty]">
              A predictable three-step workflow built for zero-surprise database migrations.
            </p>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-3 gap-5">
            {WORKFLOW_STEPS.map((item) => (
              <div
                key={item.step}
                className="rounded-xl bg-white p-5 border border-slate-200/80 shadow-[0_1px_2px_rgba(0,0,0,0.03),0_4px_12px_rgba(15,23,42,0.03)]"
              >
                <span className="inline-block text-xs font-semibold text-indigo-600 tabular-nums">{item.step}</span>
                <h3 className="mt-1.5 text-sm font-semibold text-slate-900">{item.title}</h3>
                <p className="mt-1.5 text-xs text-slate-600 leading-relaxed [text-wrap:pretty]">{item.desc}</p>
              </div>
            ))}
          </div>
        </section>
      </main>

      {/* Footer */}
      <footer className="border-t border-slate-200/80 bg-white">
        <div className="max-w-6xl mx-auto px-6 py-6 flex flex-wrap items-center justify-between gap-4 text-xs text-slate-500">
          <span>DataShifter Platform</span>
          <div className="flex items-center gap-5">
            <Link to="/docs" className="hover:text-slate-900 transition-colors duration-150">Documentation</Link>
            <Link to="/roadmap" className="hover:text-slate-900 transition-colors duration-150">Roadmap</Link>
          </div>
        </div>
      </footer>
    </div>
  );
};

export default LandingPage;
