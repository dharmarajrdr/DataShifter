import React, { useEffect, useState } from 'react';
import { pipelineApi } from '../../services/api';
import DataValidationTestCaseModal from './DataValidationTestCaseModal';

export const FAILURE_OPTIONS = [
  { value: 'STOP_WORKFLOW', title: 'Stop the workflow', desc: 'Abort entire workflow if predecessor fails', icon: 'fa-circle-stop', color: 'text-rose-600' },
  { value: 'STOP_PIPELINE', title: 'Stop this pipeline', desc: 'Halt this pipeline and downstream steps', icon: 'fa-ban', color: 'text-amber-600' },
  { value: 'CONTINUE_PIPELINE', title: 'Continue pipeline', desc: 'Execute regardless of predecessor failure', icon: 'fa-forward-step', color: 'text-blue-600' },
];

export const MISMATCH_OPTIONS = [
  { value: 'FAIL_WORKFLOW', title: "Don't proceed", desc: 'Stop this path if any test case count mismatches', icon: 'fa-circle-xmark', color: 'text-rose-600' },
  { value: 'PAUSE_FOR_APPROVAL', title: 'Pause for human approval', desc: 'Wait for Approve / Reject in Workflow Monitor', icon: 'fa-user-check', color: 'text-amber-600' },
  { value: 'WARN_AND_CONTINUE', title: 'Warn & continue', desc: 'Log mismatch warning and proceed to next stage', icon: 'fa-triangle-exclamation', color: 'text-blue-600' },
];

const WorkflowEdgeInspector = ({
  sourcePipelineId, targetPipelineId, nodes = [], edges = [], onUpdateEdge, onDeleteEdge,
}) => {
  const currentEdge = edges.find((e) => e.sourcePipelineId === sourcePipelineId && e.targetPipelineId === targetPipelineId);
  const [selectedAction, setSelectedAction] = useState(currentEdge?.onFailureAction || 'STOP_WORKFLOW');
  const [modalOpen, setModalOpen] = useState(false);
  const [editingTestCase, setEditingTestCase] = useState(null);
  const [sourceTables, setSourceTables] = useState([]);
  const [targetTables, setTargetTables] = useState([]);

  useEffect(() => {
    setSelectedAction(currentEdge?.onFailureAction || 'STOP_WORKFLOW');
  }, [currentEdge?.onFailureAction, sourcePipelineId, targetPipelineId]);

  useEffect(() => {
    if (!sourcePipelineId) return;
    let cancelled = false;
    pipelineApi.getById(sourcePipelineId).then((res) => {
      if (cancelled) return;
      const tables = res?.data?.tables || [];
      const srcSet = new Set();
      const tgtSet = new Set();
      tables.forEach((pt) => {
        if (pt.sourceTable) srcSet.add(pt.sourceTable);
        (pt.targetMappings || []).forEach((tm) => {
          if (tm.targetTable) tgtSet.add(tm.targetTable);
        });
      });
      setSourceTables(Array.from(srcSet));
      setTargetTables(Array.from(tgtSet));
    }).catch(() => {
      if (!cancelled) {
        setSourceTables([]);
        setTargetTables([]);
      }
    });
    return () => { cancelled = true; };
  }, [sourcePipelineId]);

  const src = nodes.find((n) => n.pipelineId === sourcePipelineId);
  const tgt = nodes.find((n) => n.pipelineId === targetPipelineId);

  const dataValidationEnabled = Boolean(currentEdge?.dataValidationEnabled);
  const onDataMismatchAction = currentEdge?.onDataMismatchAction || 'FAIL_WORKFLOW';
  const testCases = currentEdge?.dataValidationTestCases || [];

  const handleSelect = (action) => {
    setSelectedAction(action);
    onUpdateEdge?.(sourcePipelineId, targetPipelineId, action);
  };

  const patchEdge = (patch) => {
    onUpdateEdge?.(sourcePipelineId, targetPipelineId, patch);
  };

  const handleSaveTestCase = (tc) => {
    const exists = testCases.some((item) => item.id === tc.id);
    const nextCases = exists
      ? testCases.map((item) => (item.id === tc.id ? tc : item))
      : [...testCases, tc];
    patchEdge({ dataValidationTestCases: nextCases });
    setModalOpen(false);
    setEditingTestCase(null);
  };

  const handleDeleteTestCase = (tcId) => {
    const nextCases = testCases.filter((item) => item.id !== tcId);
    patchEdge({
      dataValidationTestCases: nextCases,
      ...(nextCases.length === 0 ? { dataValidationEnabled: false } : {}),
    });
    setModalOpen(false);
    setEditingTestCase(null);
  };

  return (
    <div id={`workflow-edge-inspector-${sourcePipelineId}-${targetPipelineId}`} className="p-5 space-y-5">
      <div id="workflow-edge-route-card" className="p-3 bg-slate-50 border border-slate-200 rounded-xl space-y-2">
        <span id="workflow-edge-route-label" className="text-[10px] font-bold text-slate-500 uppercase tracking-wider block">Connected Pipelines</span>
        <div id="workflow-edge-route-display" className="space-y-1.5 text-xs font-semibold text-slate-800">
          <div id="workflow-edge-src-node" className="flex items-center gap-1.5 truncate">
            <span className="text-slate-500 font-normal">From:</span>
            <span className="truncate">{src?.pipelineName || sourcePipelineId}</span>
          </div>
          <div id="workflow-edge-tgt-node" className="flex items-center gap-1.5 truncate">
            <span className="text-slate-500 font-normal">To:</span>
            <span className="truncate">{tgt?.pipelineName || targetPipelineId}</span>
          </div>
        </div>
      </div>

      {/* Section 1: Predecessor Failure Strategy */}
      <div id="workflow-edge-failure-options" className="space-y-2">
        <label id="workflow-edge-failure-label" className="block text-xs font-semibold uppercase text-slate-500 tracking-wider">
          On Predecessor Failure Strategy
        </label>
        {FAILURE_OPTIONS.map((opt) => {
          const isSelected = selectedAction === opt.value;
          return (
            <div
              key={opt.value}
              id={`workflow-edge-option-${opt.value}`}
              onClick={() => handleSelect(opt.value)}
              className={`p-3 rounded-xl border cursor-pointer transition-all ${
                isSelected ? 'bg-indigo-50/60 border-indigo-600 ring-2 ring-indigo-500/20' : 'bg-white border-slate-200 hover:border-slate-300'
              }`}
            >
              <div className="flex items-center gap-2">
                <i className={`fa-solid ${opt.icon} ${opt.color} text-sm`} aria-hidden="true" />
                <span className="text-xs font-semibold text-slate-900">{opt.title}</span>
              </div>
              <p className="text-[11px] text-slate-500 mt-1 ml-6">{opt.desc}</p>
            </div>
          );
        })}
      </div>

      {/* Section 2: Data Validation (After Predecessor Completes Successfully) */}
      <div id="workflow-edge-data-validation" className="pt-4 border-t border-slate-200 space-y-3">
        <div className="flex items-center justify-between">
          <div>
            <span className="block text-xs font-semibold uppercase text-slate-500 tracking-wider">
              Data Validation (After Success)
            </span>
            <p className="text-[11px] text-slate-400 mt-0.5">
              Verify source vs target counts before next stage
            </p>
          </div>
          <button
            type="button"
            role="switch"
            aria-checked={dataValidationEnabled}
            onClick={() => patchEdge({ dataValidationEnabled: !dataValidationEnabled })}
            className={`relative inline-flex h-5 w-9 shrink-0 cursor-pointer rounded-full border-2 border-transparent transition-colors ${
              dataValidationEnabled ? 'bg-indigo-600' : 'bg-slate-200'
            }`}
          >
            <span
              className={`pointer-events-none inline-block h-4 w-4 transform rounded-full bg-white shadow transition ${
                dataValidationEnabled ? 'translate-x-4' : 'translate-x-0'
              }`}
            />
          </button>
        </div>

        {dataValidationEnabled && (
          <div className="space-y-3 pt-1">
            <div className="space-y-1.5">
              <label className="block text-[11px] font-semibold uppercase text-slate-500 tracking-wider">
                On Data Mismatch
              </label>
              {MISMATCH_OPTIONS.map((opt) => {
                const isSelected = onDataMismatchAction === opt.value;
                return (
                  <div
                    key={opt.value}
                    onClick={() => patchEdge({ onDataMismatchAction: opt.value })}
                    className={`p-2.5 rounded-xl border cursor-pointer transition-all ${
                      isSelected ? 'bg-indigo-50/60 border-indigo-600 ring-2 ring-indigo-500/20' : 'bg-white border-slate-200 hover:border-slate-300'
                    }`}
                  >
                    <div className="flex items-center gap-2">
                      <i className={`fa-solid ${opt.icon} ${opt.color} text-xs`} aria-hidden="true" />
                      <span className="text-xs font-semibold text-slate-900">{opt.title}</span>
                    </div>
                    <p className="text-[11px] text-slate-500 mt-0.5 ml-5">{opt.desc}</p>
                  </div>
                );
              })}
            </div>

            <div className="space-y-2">
              <div className="flex items-center justify-between">
                <label className="text-[11px] font-semibold uppercase text-slate-500 tracking-wider">
                  Test Cases ({testCases.length})
                </label>
                <button
                  type="button"
                  onClick={() => { setEditingTestCase(null); setModalOpen(true); }}
                  className="px-2.5 py-1 rounded-lg bg-indigo-50 hover:bg-indigo-100 text-indigo-700 text-[11px] font-semibold cursor-pointer flex items-center gap-1"
                >
                  <i className="fa-solid fa-plus text-[10px]" aria-hidden="true" />
                  <span>Add Test Case</span>
                </button>
              </div>

              {testCases.length === 0 ? (
                <div className="p-3 rounded-xl border border-dashed border-slate-200 text-center text-[11px] text-slate-400">
                  No test cases configured. Click &quot;Add Test Case&quot; to add one.
                </div>
              ) : (
                <div className="space-y-1.5">
                  {testCases.map((tc) => (
                    <div
                      key={tc.id}
                      onClick={() => { setEditingTestCase(tc); setModalOpen(true); }}
                      className="p-2.5 rounded-xl border border-slate-200 bg-slate-50/70 hover:border-indigo-300 hover:bg-indigo-50/30 cursor-pointer transition-all"
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-xs font-semibold text-slate-800 truncate">{tc.title}</span>
                        <i className="fa-solid fa-pen text-[10px] text-slate-400" aria-hidden="true" />
                      </div>
                      <div className="text-[11px] text-slate-500 mt-1 truncate">
                        {tc.sourceTable} → {tc.targetTable}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        )}
      </div>

      <div id="workflow-edge-actions" className="pt-2 border-t border-slate-200">
        <button
          id="workflow-edge-delete-btn"
          type="button"
          onClick={() => onDeleteEdge?.(sourcePipelineId, targetPipelineId)}
          className="w-full py-2 px-3 rounded-lg border border-rose-200 hover:bg-rose-50 text-xs font-medium text-rose-600 flex items-center justify-center gap-1.5 cursor-pointer transition-colors"
        >
          <i className="fa-solid fa-link-slash text-[10px]" aria-hidden="true" />
          <span>Delete Connection Link</span>
        </button>
      </div>

      <DataValidationTestCaseModal
        isOpen={modalOpen}
        initialTestCase={editingTestCase}
        existingTestCases={testCases}
        sourceTables={sourceTables}
        targetTables={targetTables}
        onClose={() => { setModalOpen(false); setEditingTestCase(null); }}
        onSave={handleSaveTestCase}
        onDelete={handleDeleteTestCase}
      />
    </div>
  );
};

export default WorkflowEdgeInspector;
