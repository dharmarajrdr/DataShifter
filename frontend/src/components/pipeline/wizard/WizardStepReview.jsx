import React from 'react';

/**
 * Step 5: Architectural Summary & Sequential Review (<= 100 lines).
 */
export const WizardStepReview = ({
  id = 'wizard-step-review',
  config,
  namespaces = [],
}) => {
  const ns = namespaces.find((n) => n.id === config.namespaceId)?.name || 'Default';
  const pairs = config.entityPairs?.filter((p) => p.sourceEntity || p.targetEntity) || [];
  const isCdc = ['oracle-trail', 'oracle-gg-reader', 'postgres-wal', 'postgres-wal-reader'].includes(config.sourceAdapter);

  return (
    <div id={id} className="wizard-step-review-panel w-full py-2 space-y-4">
      <div id={`${id}-header`}>
        <h3 id={`${id}-title`} className="text-base font-semibold text-slate-900">
          Review Pipeline Architecture
        </h3>
        <p id={`${id}-subtitle`} className="text-xs text-slate-500 mt-0.5">
          Verify configuration before provisioning the pipeline and opening the Column Mapping Board.
        </p>
      </div>

      {/* Summary Banner */}
      <div className="p-4 bg-white border border-slate-200 rounded-xl space-y-3">
        <div className="flex items-start justify-between gap-3 flex-wrap">
          <div>
            <div className="text-sm font-bold text-slate-900">{config.name || 'Untitled Pipeline'}</div>
            {config.description && <p className="text-xs text-slate-500 mt-0.5">{config.description}</p>}
          </div>
          <div className="flex items-center gap-2">
            <span className="px-2.5 py-0.5 rounded-full text-[11px] font-semibold bg-indigo-50 text-indigo-700 border border-indigo-200">
              {ns}
            </span>
            <span className="px-2.5 py-0.5 rounded-full text-[11px] font-semibold bg-slate-100 text-slate-700 border border-slate-200">
              {isCdc ? 'CDC' : 'BATCH'}
            </span>
          </div>
        </div>

        {/* Source -> Target Flow */}
        <div className="grid grid-cols-1 sm:grid-cols-[1fr_auto_1fr] gap-2.5 items-center pt-2 border-t border-slate-100 text-xs">
          <div className="p-2.5 rounded-lg bg-slate-50 border border-slate-200">
            <div className="text-[10px] font-bold uppercase tracking-wider text-slate-400">Source Adapter</div>
            <div className="font-semibold text-slate-800 mt-0.5">{config.sourceAdapter || '—'}</div>
          </div>
          <div className="hidden sm:flex items-center justify-center text-indigo-500 px-1">
            <i className="fa-solid fa-arrow-right" />
          </div>
          <div className="p-2.5 rounded-lg bg-slate-50 border border-slate-200">
            <div className="text-[10px] font-bold uppercase tracking-wider text-slate-400">Target Adapter</div>
            <div className="font-semibold text-slate-800 mt-0.5">{config.targetAdapter || '—'}</div>
          </div>
        </div>
      </div>

      {/* Table Mappings */}
      <div className="bg-white border border-slate-200 rounded-xl overflow-hidden">
        <div className="px-4 py-2.5 bg-slate-50 border-b border-slate-200 flex items-center justify-between">
          <span className="text-[11px] font-bold uppercase tracking-wider text-slate-600">
            Table Mappings ({pairs.length})
          </span>
        </div>
        {pairs.length === 0 ? (
          <div className="p-4 text-xs text-slate-400 italic text-center">No table mappings configured</div>
        ) : (
          <table className="w-full text-xs text-left">
            <thead className="bg-slate-50/60 text-[11px] text-slate-500 border-b border-slate-200">
              <tr>
                <th className="px-4 py-2 font-semibold w-12">#</th>
                <th className="px-4 py-2 font-semibold">Source Table</th>
                <th className="px-4 py-2 font-semibold w-8"></th>
                <th className="px-4 py-2 font-semibold">Target Table</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 font-mono text-[11px]">
              {pairs.map((p, i) => (
                <tr key={i} className="hover:bg-slate-50/70">
                  <td className="px-4 py-2 text-slate-400">{i + 1}</td>
                  <td className="px-4 py-2 text-slate-800 font-medium">{p.sourceEntity || '—'}</td>
                  <td className="px-4 py-2 text-indigo-500 text-center">&rarr;</td>
                  <td className="px-4 py-2 text-indigo-700 font-medium">{p.targetEntity || '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </div>
  );
};

export default WizardStepReview;
