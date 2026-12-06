import React, { useState } from 'react';
import { createPortal } from 'react-dom';
import { workflowApi } from '../../services/api';
import { useNotification } from '../../contexts/NotificationContext';

const STATUS_BADGE = {
  PASSED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  APPROVED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  FAILED: 'bg-rose-50 text-rose-700 border-rose-200',
  REJECTED: 'bg-rose-50 text-rose-700 border-rose-200',
  WAITING_APPROVAL: 'bg-amber-50 text-amber-700 border-amber-200',
};

const WorkflowDataValidationPanel = ({ workflow, edge, onClose, onResolved }) => {
  const notify = useNotification();
  const [submitting, setSubmitting] = useState(false);
  const [expandedIds, setExpandedIds] = useState({});

  if (!edge) return null;

  const nodes = workflow?.nodes || [];
  const getPipelineName = (pid) => nodes.find((n) => n.pipelineId === pid)?.pipelineName || pid;

  const status = edge.dataValidationStatus || 'PENDING';
  const results = edge.dataValidationResults || [];
  const testCases = edge.dataValidationTestCases || [];
  const isWaiting = status === 'WAITING_APPROVAL';

  const toggleExpand = (key) => {
    setExpandedIds((prev) => ({ ...prev, [key]: !prev[key] }));
  };

  const handleResolve = async (approve) => {
    setSubmitting(true);
    try {
      const res = await workflowApi.resolveEdgeDataValidation(workflow.id, edge.id, approve);
      notify.success(approve ? 'Data validation approved — continuing path' : 'Data validation rejected — path skipped');
      onResolved?.(res?.data);
      onClose?.();
    } catch (err) {
      notify.error(err?.response?.data?.message || err?.message || 'Failed to submit decision');
    } finally {
      setSubmitting(false);
    }
  };

  return createPortal(
    <div
      className="fixed inset-0 z-[9999] bg-slate-900/50 backdrop-blur-xs flex justify-end"
      onClick={onClose}
    >
      <div
        className="w-full max-w-md h-full bg-white shadow-2xl border-l border-slate-200 flex flex-col"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="px-5 py-4 border-b border-slate-200 bg-slate-50 flex items-center justify-between gap-3">
          <div className="min-w-0">
            <div className="flex items-center gap-2">
              <i className="fa-solid fa-vial text-indigo-600 text-sm" aria-hidden="true" />
              <h3 className="text-sm font-semibold text-slate-900">Data Validation Results</h3>
            </div>
            <div className="flex items-center gap-1.5 text-xs text-slate-600 mt-1 truncate">
              <span className="truncate font-medium">{getPipelineName(edge.sourcePipelineId)}</span>
              <i className="fa-solid fa-arrow-right text-[10px] text-slate-400" aria-hidden="true" />
              <span className="truncate font-medium">{getPipelineName(edge.targetPipelineId)}</span>
            </div>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            <span className={`px-2 py-0.5 rounded-full border text-[11px] font-semibold ${STATUS_BADGE[status] || 'bg-slate-100 text-slate-600 border-slate-200'}`}>
              {status.replace('_', ' ')}
            </span>
            <button
              type="button"
              onClick={onClose}
              className="text-slate-400 hover:text-slate-600 cursor-pointer p-1"
              aria-label="Close drawer"
            >
              <i className="fa-solid fa-xmark text-sm" />
            </button>
          </div>
        </div>

        <div className="flex-1 overflow-y-auto p-5 space-y-3">
          {results.length === 0 ? (
            <div className="p-6 text-center text-xs text-slate-400 border border-dashed border-slate-200 rounded-xl">
              No validation results recorded yet.
            </div>
          ) : (
            results.map((r, idx) => {
              const key = r.testCaseId || String(idx);
              const isExpanded = Boolean(expandedIds[key]);
              const tcConfig = testCases.find((tc) => tc.id === r.testCaseId) || {};

              return (
                <div
                  key={key}
                  className={`border rounded-xl overflow-hidden transition-all ${
                    r.passed ? 'border-slate-200 bg-white' : 'border-rose-200 bg-rose-50/30'
                  }`}
                >
                  <div
                    onClick={() => toggleExpand(key)}
                    className="px-4 py-3 flex items-center justify-between gap-3 cursor-pointer hover:bg-slate-50/70"
                  >
                    <div className="min-w-0 flex-1">
                      <div className="flex items-center gap-2">
                        <i
                          className={`fa-solid ${isExpanded ? 'fa-chevron-down' : 'fa-chevron-right'} text-[10px] text-slate-400`}
                          aria-hidden="true"
                        />
                        <span className="text-xs font-semibold text-slate-900 truncate">{r.title}</span>
                      </div>
                      <div className="mt-1 ml-4 font-mono text-[11px] text-slate-600">
                        Src: <span className="font-semibold text-slate-900">{r.sourceCount ?? '—'}</span>
                        <span className="mx-1.5 text-slate-300">|</span>
                        Tgt: <span className="font-semibold text-slate-900">{r.targetCount ?? '—'}</span>
                      </div>
                    </div>

                    <span
                      className={`px-2 py-0.5 rounded-full text-[11px] font-semibold shrink-0 ${
                        r.passed ? 'bg-emerald-50 text-emerald-700' : 'bg-rose-100 text-rose-700'
                      }`}
                    >
                      {r.passed ? 'PASSED' : 'FAILED'}
                    </span>
                  </div>

                  {isExpanded && (
                    <div className="px-4 py-3 border-t border-slate-200/70 bg-slate-50/80 space-y-2 text-[11px]">
                      <div>
                        <span className="font-semibold text-slate-600">Source Table: </span>
                        <span className="font-mono text-slate-800">{tcConfig.sourceTable || r.sourceTable}</span>
                        {tcConfig.sourceWhere && (
                          <div className="mt-0.5 font-mono text-slate-500">WHERE {tcConfig.sourceWhere}</div>
                        )}
                      </div>
                      <div>
                        <span className="font-semibold text-slate-600">Target Table: </span>
                        <span className="font-mono text-slate-800">{tcConfig.targetTable || r.targetTable}</span>
                        {tcConfig.targetWhere && (
                          <div className="mt-0.5 font-mono text-slate-500">WHERE {tcConfig.targetWhere}</div>
                        )}
                      </div>
                      {r.errorMessage && (
                        <div className="p-2 rounded-lg bg-rose-50 border border-rose-200 text-rose-700">
                          {r.errorMessage}
                        </div>
                      )}
                    </div>
                  )}

                  {!r.passed && isWaiting && (
                    <div className="px-4 py-2.5 border-t border-rose-200/70 bg-white flex items-center justify-end gap-2">
                      <button
                        type="button"
                        disabled={submitting}
                        onClick={() => handleResolve(false)}
                        className="px-3 py-1.5 rounded-lg border border-rose-200 hover:bg-rose-50 disabled:opacity-50 text-rose-600 text-xs font-semibold cursor-pointer"
                      >
                        Reject
                      </button>
                      <button
                        type="button"
                        disabled={submitting}
                        onClick={() => handleResolve(true)}
                        className="px-3 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-700 disabled:opacity-50 text-white text-xs font-semibold cursor-pointer"
                      >
                        Approve &amp; Continue
                      </button>
                    </div>
                  )}
                </div>
              );
            })
          )}
        </div>
      </div>
    </div>,
    document.body
  );
};

export default WorkflowDataValidationPanel;
