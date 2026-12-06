import React, { useState } from 'react';
import { workflowApi } from '../../services/api';
import { useNotification } from '../../contexts/NotificationContext';

const STATUS_BADGE = {
  PASSED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  APPROVED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  FAILED: 'bg-rose-50 text-rose-700 border-rose-200',
  REJECTED: 'bg-rose-50 text-rose-700 border-rose-200',
  WAITING_APPROVAL: 'bg-amber-50 text-amber-700 border-amber-200',
};

const WorkflowDataValidationPanel = ({ workflow, onResolved }) => {
  const notify = useNotification();
  const [submittingEdgeId, setSubmittingEdgeId] = useState(null);

  const nodes = workflow?.nodes || [];
  const edges = (workflow?.edges || []).filter(
    (e) => e.dataValidationEnabled && (e.dataValidationStatus || (e.dataValidationResults && e.dataValidationResults.length > 0))
  );

  if (edges.length === 0) return null;

  const getPipelineName = (pid) => nodes.find((n) => n.pipelineId === pid)?.pipelineName || pid;

  const handleResolve = async (edgeId, approve) => {
    setSubmittingEdgeId(edgeId);
    try {
      const res = await workflowApi.resolveEdgeDataValidation(workflow.id, edgeId, approve);
      notify.success(approve ? 'Data validation approved — continuing path' : 'Data validation rejected — path skipped');
      onResolved?.(res?.data);
    } catch (err) {
      notify.error(err?.response?.data?.message || err?.message || 'Failed to submit decision');
    } finally {
      setSubmittingEdgeId(null);
    }
  };

  return (
    <div className="bg-white border border-slate-200 rounded-xl p-5 shadow-xs space-y-4">
      <div className="flex items-center justify-between">
        <div>
          <h3 className="text-sm font-semibold text-slate-900">Data Validation Results</h3>
          <p className="text-xs text-slate-500">Source vs Target count checks between workflow stages</p>
        </div>
      </div>

      <div className="space-y-4">
        {edges.map((edge) => {
          const status = edge.dataValidationStatus || 'PENDING';
          const results = edge.dataValidationResults || [];
          const isWaiting = status === 'WAITING_APPROVAL';
          const isBusy = submittingEdgeId === edge.id;

          return (
            <div key={edge.id} className="border border-slate-200 rounded-xl overflow-hidden">
              <div className="px-4 py-3 bg-slate-50 border-b border-slate-200 flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-2 text-xs font-semibold text-slate-800">
                  <span>{getPipelineName(edge.sourcePipelineId)}</span>
                  <i className="fa-solid fa-arrow-right text-slate-400 text-[10px]" aria-hidden="true" />
                  <span>{getPipelineName(edge.targetPipelineId)}</span>
                </div>

                <div className="flex items-center gap-2">
                  <span className={`px-2 py-0.5 rounded-full border text-[11px] font-semibold ${STATUS_BADGE[status] || 'bg-slate-100 text-slate-600 border-slate-200'}`}>
                    {status.replace('_', ' ')}
                  </span>

                  {isWaiting && (
                    <div className="flex items-center gap-1.5 ml-2">
                      <button
                        type="button"
                        disabled={isBusy}
                        onClick={() => handleResolve(edge.id, true)}
                        className="px-3 py-1 rounded-lg bg-emerald-600 hover:bg-emerald-700 disabled:opacity-50 text-white text-xs font-semibold cursor-pointer"
                      >
                        Approve &amp; Continue
                      </button>
                      <button
                        type="button"
                        disabled={isBusy}
                        onClick={() => handleResolve(edge.id, false)}
                        className="px-3 py-1 rounded-lg bg-rose-600 hover:bg-rose-700 disabled:opacity-50 text-white text-xs font-semibold cursor-pointer"
                      >
                        Reject
                      </button>
                    </div>
                  )}
                </div>
              </div>

              {results.length > 0 && (
                <div className="divide-y divide-slate-100">
                  {results.map((r, idx) => (
                    <div key={r.testCaseId || idx} className="px-4 py-2.5 flex flex-wrap items-center justify-between gap-2 text-xs">
                      <div className="min-w-0">
                        <div className="font-semibold text-slate-800">{r.title}</div>
                        <div className="text-[11px] text-slate-500">
                          {r.sourceTable} → {r.targetTable}
                        </div>
                        {r.errorMessage && (
                          <div className="text-[11px] text-rose-600 mt-0.5">{r.errorMessage}</div>
                        )}
                      </div>
                      <div className="flex items-center gap-4">
                        <div className="text-right font-mono text-[11px]">
                          <span className="text-slate-500">Src: </span>
                          <span className="font-semibold text-slate-900">{r.sourceCount ?? '—'}</span>
                          <span className="mx-1.5 text-slate-300">|</span>
                          <span className="text-slate-500">Tgt: </span>
                          <span className="font-semibold text-slate-900">{r.targetCount ?? '—'}</span>
                        </div>
                        <span className={`px-2 py-0.5 rounded-full text-[11px] font-semibold ${r.passed ? 'bg-emerald-50 text-emerald-700' : 'bg-rose-50 text-rose-700'}`}>
                          {r.passed ? 'PASSED' : 'FAILED'}
                        </span>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          );
        })}
      </div>
    </div>
  );
};

export default WorkflowDataValidationPanel;
