import { useState } from 'react';
import { createPortal } from 'react-dom';
import { useAuth } from '../../contexts/AuthContext';
import { useNotification } from '../../contexts/NotificationContext';
import { workflowApi } from '../../services/api';

const STATUS_BADGE = {
  PASSED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  APPROVED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  FAILED: 'bg-rose-50 text-rose-700 border-rose-200',
  REJECTED: 'bg-rose-50 text-rose-700 border-rose-200',
  WAITING_APPROVAL: 'bg-amber-50 text-amber-700 border-amber-200',
  NOT_YET_RUN: 'bg-slate-100 text-slate-600 border-slate-200',
};

const formatDateTime12h = (iso) => {
  if (!iso) return '—';
  return new Date(iso).toLocaleString(undefined, {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
    second: '2-digit',
    hour12: true,
    timeZoneName: 'short',
  });
};

const EdgeValidationContent = ({ workflow, edge, onResolved, onClose }) => {
  const { user } = useAuth();
  const notify = useNotification();
  const [submitting, setSubmitting] = useState(false);
  const [expandedIds, setExpandedIds] = useState({});

  const nodes = workflow?.nodes || [];
  const getPipelineName = (pid) => nodes.find((n) => n.pipelineId === pid)?.pipelineName || pid;

  const status = edge.dataValidationStatus || 'NOT_YET_RUN';
  const results = edge.dataValidationResults || [];
  const testCases = edge.dataValidationTestCases || [];
  const isWaiting = status === 'WAITING_APPROVAL';
  const approvers = workflow?.approverUserIds || (workflow?.creatorId ? [workflow.creatorId] : []);
  const canApprove = Boolean(user?.id && approvers.includes(user.id));

  // If results haven't been executed yet, map configured test cases as NOT YET RUN
  const displayItems = results.length > 0
    ? results.map((r, idx) => ({
        key: r.testCaseId || String(idx),
        testCaseId: r.testCaseId,
        title: r.title,
        sourceTable: r.sourceTable,
        targetTable: r.targetTable,
        sourceCount: r.sourceCount,
        targetCount: r.targetCount,
        errorMessage: r.errorMessage,
        statusLabel: r.passed ? 'PASSED' : 'FAILED',
        passed: r.passed,
      }))
    : testCases.map((tc, idx) => ({
        key: tc.id || String(idx),
        testCaseId: tc.id,
        title: tc.title,
        sourceTable: tc.sourceTable,
        targetTable: tc.targetTable,
        sourceCount: null,
        targetCount: null,
        errorMessage: null,
        statusLabel: 'NOT YET RUN',
        passed: null,
      }));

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

  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between gap-2 pb-2 border-b border-slate-200">
        <div className="min-w-0">
          <div className="flex items-center gap-1.5 text-xs text-slate-700 truncate">
            <span className="truncate font-semibold">{getPipelineName(edge.sourcePipelineId)}</span>
            <i className="fa-solid fa-arrow-right text-[10px] text-slate-400" aria-hidden="true" />
            <span className="truncate font-semibold">{getPipelineName(edge.targetPipelineId)}</span>
          </div>
          {(() => {
            const failedAt = edge.dataValidationRequestedAt || results.find((r) => !r.passed)?.executedAt || results[0]?.executedAt;
            const showResolved = edge.dataValidationResolvedBy && (status === 'APPROVED' || status === 'REJECTED');
            if (!failedAt && !showResolved) return null;
            return (
              <div className="text-[11px] text-slate-500 mt-1 space-y-0.5">
                {failedAt && (
                  <div>
                    <span className="font-semibold text-slate-600">Data Validation failed at:</span>{' '}
                    <span className="font-medium text-slate-800">{formatDateTime12h(failedAt)}</span>
                  </div>
                )}
                {showResolved && (
                  <div>
                    <span className="font-semibold text-slate-600">
                      {status === 'APPROVED' ? 'Approved By:' : 'Rejected By:'}
                    </span>{' '}
                    <span className="font-medium text-slate-800">{edge.dataValidationResolvedBy}</span>
                    {edge.dataValidationResolvedAt && (
                      <>
                        <span className="font-semibold text-slate-600 ml-1">
                          at
                        </span>{' '}
                        <span className="font-medium text-slate-800">{formatDateTime12h(edge.dataValidationResolvedAt)}</span>
                      </>
                    )}
                  </div>
                )}
              </div>
            );
          })()}
        </div>
        <span className={`px-2 py-0.5 rounded-full border text-[11px] font-semibold shrink-0 ${STATUS_BADGE[status] || STATUS_BADGE.NOT_YET_RUN}`}>
          {status.replace(/_/g, ' ')}
        </span>
      </div>

      {displayItems.length === 0 ? (
        <div className="p-6 text-center text-xs text-slate-400 border border-dashed border-slate-200 rounded-xl">
          No test cases configured.
        </div>
      ) : (
        displayItems.map((item) => {
          const isExpanded = Boolean(expandedIds[item.key]);
          const tcConfig = testCases.find((tc) => tc.id === item.testCaseId) || {};
          const isFailed = item.passed === false;
          const isPassed = item.passed === true;

          return (
            <div
              key={item.key}
              className={`border rounded-xl overflow-hidden transition-all ${
                isFailed ? 'border-rose-200 bg-rose-50/30' : 'border-slate-200 bg-white'
              }`}
            >
              <div
                onClick={() => toggleExpand(item.key)}
                className="px-4 py-3 flex items-center justify-between gap-3 cursor-pointer hover:bg-slate-50/70"
              >
                <div className="min-w-0 flex-1">
                  <div className="flex items-center gap-2">
                    <i
                      className={`fa-solid ${isExpanded ? 'fa-chevron-down' : 'fa-chevron-right'} text-[10px] text-slate-400`}
                      aria-hidden="true"
                    />
                    <span className="text-xs font-semibold text-slate-900 truncate">{item.title}</span>
                  </div>
                  <div className="mt-1 ml-4 font-mono text-[11px] text-slate-600">
                    Src: <span className="font-semibold text-slate-900">{item.sourceCount ?? '—'}</span>
                    <span className="mx-1.5 text-slate-300">|</span>
                    Tgt: <span className="font-semibold text-slate-900">{item.targetCount ?? '—'}</span>
                  </div>
                </div>

                <span
                  className={`px-2 py-0.5 rounded-full text-[11px] font-semibold shrink-0 ${
                    isPassed
                      ? 'bg-emerald-50 text-emerald-700'
                      : isFailed
                        ? 'bg-rose-100 text-rose-700'
                        : 'bg-slate-100 text-slate-600'
                  }`}
                >
                  {item.statusLabel}
                </span>
              </div>

              {isExpanded && (
                <div className="px-4 py-3 border-t border-slate-200/70 bg-slate-50/80 space-y-2 text-[11px]">
                  <div>
                    <span className="font-semibold text-slate-600">Source Table: </span>
                    <span className="font-mono text-slate-800">{tcConfig.sourceTable || item.sourceTable}</span>
                    {tcConfig.sourceWhere && (
                      <div className="mt-0.5 font-mono text-slate-500">WHERE {tcConfig.sourceWhere}</div>
                    )}
                  </div>
                  <div>
                    <span className="font-semibold text-slate-600">Target Table: </span>
                    <span className="font-mono text-slate-800">{tcConfig.targetTable || item.targetTable}</span>
                    {tcConfig.targetWhere && (
                      <div className="mt-0.5 font-mono text-slate-500">WHERE {tcConfig.targetWhere}</div>
                    )}
                  </div>
                  {item.errorMessage && (
                    <div className="p-2 rounded-lg bg-rose-50 border border-rose-200 text-rose-700">
                      {item.errorMessage}
                    </div>
                  )}
                </div>
              )}

              {isFailed && isWaiting && canApprove && (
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
  );
};

const WorkflowDataValidationPanel = ({ workflow, edge, mode = 'drawer', onClose, onResolved }) => {
  if (mode === 'inline') {
    const enabledEdges = (workflow?.edges || []).filter((e) => e.dataValidationEnabled);
    if (enabledEdges.length === 0) {
      return (
        <div className="bg-white border border-slate-200 rounded-xl p-8 text-center text-xs text-slate-500">
          No data validation test cases configured for any connection link in this workflow.
        </div>
      );
    }
    return (
      <div className="bg-white border border-slate-200 rounded-xl p-5 space-y-6">
        {enabledEdges.map((e) => (
          <EdgeValidationContent
            key={e.id || `${e.sourcePipelineId}-${e.targetPipelineId}`}
            workflow={workflow}
            edge={e}
            onResolved={onResolved}
          />
        ))}
      </div>
    );
  }

  if (!edge) return null;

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
          <div className="flex items-center gap-2">
            <i className="fa-solid fa-vial text-indigo-600 text-sm" aria-hidden="true" />
            <h3 className="text-sm font-semibold text-slate-900">Data Validation Results</h3>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="text-slate-400 hover:text-slate-600 cursor-pointer p-1"
            aria-label="Close drawer"
          >
            <i className="fa-solid fa-xmark text-sm" />
          </button>
        </div>

        <div className="flex-1 overflow-y-auto p-5">
          <EdgeValidationContent
            workflow={workflow}
            edge={edge}
            onResolved={onResolved}
            onClose={onClose}
          />
        </div>
      </div>
    </div>,
    document.body
  );
};

export default WorkflowDataValidationPanel;
