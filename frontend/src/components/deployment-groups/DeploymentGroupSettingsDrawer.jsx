import { AlertTriangle, X } from 'lucide-react';
import { useEffect, useState } from 'react';

const STRATEGY_OPTIONS = [
  {
    value: 'WEIGHTED_LOAD',
    label: 'Weighted Load',
    description:
      'Balances deployments across eligible nodes using a weighted combination of active pipelines, CPU usage, and available memory.',
  },
  {
    value: 'LEAST_APPS',
    label: 'Least Apps',
    description: 'Selects the eligible node currently running the fewest active pipelines.',
  },
  {
    value: 'LEAST_CPU',
    label: 'Least CPU',
    description: 'Selects the eligible node with the lowest current CPU utilization.',
  },
  {
    value: 'LEAST_MEMORY',
    label: 'Least Memory',
    description: 'Selects the eligible node with the highest available free memory.',
  },
];

const DEFAULT_MAX_CPU = 85;
const DEFAULT_MIN_FREE_MEMORY = 20;

export const DeploymentGroupSettingsDrawer = ({
  isOpen,
  onClose,
  onSubmit,
  group,
  workerNodes = [],
  submitting = false,
}) => {
  const isDefault = Boolean(group?.isDefault || group?.default || group?.name?.toLowerCase() === 'default');
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [communicationMode, setCommunicationMode] = useState('PULL');
  const [selectedNodeIds, setSelectedNodeIds] = useState([]);
  const [strategy, setStrategy] = useState('WEIGHTED_LOAD');
  const [maxCpuEnabled, setMaxCpuEnabled] = useState(false);
  const [maxCpuPercent, setMaxCpuPercent] = useState(DEFAULT_MAX_CPU);
  const [minFreeMemEnabled, setMinFreeMemEnabled] = useState(false);
  const [minFreeMemPercent, setMinFreeMemPercent] = useState(DEFAULT_MIN_FREE_MEMORY);

  useEffect(() => {
    if (!isOpen || !group) return;
    setName(group.name || '');
    setDescription(group.description || '');
    setCommunicationMode(group.communicationMode || 'PULL');
    const existingIds = Array.isArray(group.nodeIds)
      ? group.nodeIds
      : Array.isArray(group.nodes)
        ? group.nodes.map((n) => n.id)
        : [];
    setSelectedNodeIds(existingIds);
    setStrategy(group.selectionStrategy || group.nodeSelectionStrategy || 'WEIGHTED_LOAD');
    const cpuVal = group.maxCpuPercent ?? group.maxCpuUsagePercent;
    const hasCpu = cpuVal != null;
    setMaxCpuEnabled(hasCpu);
    setMaxCpuPercent(hasCpu ? Number(cpuVal) : DEFAULT_MAX_CPU);

    const hasMem = group.minFreeMemoryPercent != null;
    setMinFreeMemEnabled(hasMem);
    setMinFreeMemPercent(hasMem ? Number(group.minFreeMemoryPercent) : DEFAULT_MIN_FREE_MEMORY);
  }, [isOpen, group]);

  if (!isOpen || !group) return null;

  const selectedStrategy =
    STRATEGY_OPTIONS.find((opt) => opt.value === strategy) || STRATEGY_OPTIONS[0];

  const initialStrategy = group.selectionStrategy || group.nodeSelectionStrategy || 'WEIGHTED_LOAD';
  const initialCpu = group.maxCpuPercent ?? group.maxCpuUsagePercent ?? null;
  const initialMem = group.minFreeMemoryPercent ?? null;
  const initialNodeIds = Array.isArray(group.nodeIds)
    ? group.nodeIds
    : Array.isArray(group.nodes)
      ? group.nodes.map((n) => n.id)
      : [];
  const currentCpu = maxCpuEnabled ? Number(maxCpuPercent) : null;
  const currentMem = minFreeMemEnabled ? Number(minFreeMemPercent) : null;
  const nodesChanged =
    !isDefault &&
    (selectedNodeIds.length !== initialNodeIds.length ||
      selectedNodeIds.some((id) => !initialNodeIds.includes(id)));
  const hasChanges =
    strategy !== initialStrategy ||
    currentCpu !== (initialCpu != null ? Number(initialCpu) : null) ||
    currentMem !== (initialMem != null ? Number(initialMem) : null) ||
    (!isDefault &&
      (name.trim() !== (group.name || '') ||
        description.trim() !== (group.description || '') ||
        communicationMode !== (group.communicationMode || 'PULL') ||
        nodesChanged));

  const handleResetToDefaults = () => {
    setStrategy('WEIGHTED_LOAD');
    setMaxCpuEnabled(false);
    setMaxCpuPercent(DEFAULT_MAX_CPU);
    setMinFreeMemEnabled(false);
    setMinFreeMemPercent(DEFAULT_MIN_FREE_MEMORY);
  };

  const toggleNode = (nodeId) => {
    setSelectedNodeIds((prev) =>
      prev.includes(nodeId) ? prev.filter((id) => id !== nodeId) : [...prev, nodeId]
    );
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    onSubmit({
      ...(!isDefault
        ? {
            name: name.trim(),
            description: description.trim(),
            communicationMode,
            nodeIds: selectedNodeIds,
          }
        : {}),
      selectionStrategy: strategy,
      maxCpuPercent: maxCpuEnabled ? Number(maxCpuPercent) : null,
      minFreeMemoryPercent: minFreeMemEnabled ? Number(minFreeMemPercent) : null,
    });
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="deployment-group-settings-title"
      data-testid="deployment-group-settings-drawer"
      className="fixed inset-0 !mt-0 z-50 flex justify-end bg-black/40"
    >
      <div className="flex h-full w-full max-w-md flex-col border-l border-slate-200 bg-white shadow-2xl">
        {/* Header */}
        <div className="flex items-center justify-between border-b border-slate-200 px-6 py-4">
          <div>
            <h2
              id="deployment-group-settings-title"
              className="text-lg font-semibold text-slate-900"
            >
              Group Settings
            </h2>
            <p className="text-xs text-slate-500">{group.name}</p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close settings drawer"
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {/* Body */}
        <form onSubmit={handleSubmit} className="flex flex-1 flex-col overflow-y-auto">
          <div className="flex-1 space-y-6 p-6">
            {!isDefault && (
              <>
                <div className="space-y-3">
                  <div>
                    <label htmlFor="settings-group-name" className="mb-1 block text-xs font-medium text-slate-700">
                      Group Name
                    </label>
                    <input
                      id="settings-group-name"
                      type="text"
                      value={name}
                      onChange={(e) => setName(e.target.value)}
                      required
                      className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-brand focus:outline-none focus:ring-2 focus:ring-brand/20"
                    />
                  </div>
                  <div>
                    <label htmlFor="settings-group-desc" className="mb-1 block text-xs font-medium text-slate-700">
                      Description
                    </label>
                    <input
                      id="settings-group-desc"
                      type="text"
                      value={description}
                      onChange={(e) => setDescription(e.target.value)}
                      className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-brand focus:outline-none focus:ring-2 focus:ring-brand/20"
                    />
                  </div>
                  <div>
                    <label htmlFor="settings-group-mode" className="mb-1 block text-xs font-medium text-slate-700">
                      Communication Mode
                    </label>
                    <select
                      id="settings-group-mode"
                      value={communicationMode}
                      onChange={(e) => setCommunicationMode(e.target.value)}
                      className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-brand focus:outline-none focus:ring-2 focus:ring-brand/20"
                    >
                      <option value="PULL">PULL (Recommended)</option>
                      <option value="PUSH">PUSH</option>
                    </select>
                  </div>
                  <div>
                    <span className="mb-1.5 block text-xs font-medium text-slate-700">
                      Worker Nodes ({selectedNodeIds.length} selected)
                    </span>
                    <div className="max-h-36 space-y-1.5 overflow-y-auto rounded-lg border border-slate-200 p-2.5">
                      {workerNodes.length === 0 ? (
                        <p className="text-xs text-slate-500">No worker nodes available.</p>
                      ) : (
                        workerNodes.map((node) => (
                          <label key={node.id} className="flex cursor-pointer items-center justify-between rounded px-2 py-1 hover:bg-slate-50">
                            <span className="flex items-center gap-2 text-xs font-medium text-slate-800">
                              <input
                                type="checkbox"
                                checked={selectedNodeIds.includes(node.id)}
                                onChange={() => toggleNode(node.id)}
                                className="h-3.5 w-3.5 rounded border-slate-300 text-brand focus:ring-brand"
                              />
                              {node.name}
                            </span>
                            <span className="text-[11px] text-slate-400">{node.host}:{node.port}</span>
                          </label>
                        ))
                      )}
                    </div>
                  </div>
                </div>
                <hr className="border-slate-200" />
              </>
            )}
            {/* Node Selection Strategy */}
            <div className="space-y-2">
              <label
                htmlFor="node-selection-strategy"
                className="block text-sm font-medium text-slate-700"
              >
                Node Selection Strategy
              </label>
              <select
                id="node-selection-strategy"
                value={strategy}
                onChange={(e) => setStrategy(e.target.value)}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500"
              >
                {STRATEGY_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
              <p className="text-xs text-slate-500">{selectedStrategy.description}</p>
            </div>

            {/* Node Eligibility Thresholds */}
            <div className="space-y-4">
              <h3 className="text-sm font-medium text-slate-700">Node Eligibility Thresholds</h3>

              {/* Max CPU Usage (%) */}
              <div className="rounded-lg border border-slate-200 p-4 space-y-3">
                <div className="flex items-center justify-between">
                  <div>
                    <span className="text-sm font-medium text-slate-800">Max CPU Usage (%)</span>
                    <p className="text-xs text-slate-500">
                      Exclude nodes exceeding this CPU utilization
                    </p>
                  </div>
                  <button
                    type="button"
                    role="switch"
                    aria-checked={maxCpuEnabled}
                    aria-label="Toggle Max CPU Usage threshold"
                    onClick={() => {
                      const next = !maxCpuEnabled;
                      setMaxCpuEnabled(next);
                      if (next && !maxCpuPercent) {
                        setMaxCpuPercent(DEFAULT_MAX_CPU);
                      }
                    }}
                    className={`relative inline-flex h-6 w-11 shrink-0 cursor-pointer rounded-full border-2 border-transparent transition-colors ${
                      maxCpuEnabled ? 'bg-brand' : 'bg-slate-200'
                    }`}
                  >
                    <span
                      className={`pointer-events-none inline-block h-5 w-5 transform rounded-full bg-white shadow transition ${
                        maxCpuEnabled ? 'translate-x-5' : 'translate-x-0'
                      }`}
                    />
                  </button>
                </div>

                {maxCpuEnabled && (
                  <div className="flex items-center gap-3 pt-1">
                    <input
                      id="max-cpu-slider"
                      type="range"
                      min={1}
                      max={100}
                      value={maxCpuPercent}
                      onChange={(e) => setMaxCpuPercent(Number(e.target.value))}
                      aria-label="Max CPU Usage percentage"
                      className="w-full accent-blue-600"
                    />
                    <span className="w-12 text-right text-sm font-semibold text-slate-700">
                      {maxCpuPercent}%
                    </span>
                  </div>
                )}
              </div>

              {/* Min Free Memory (%) */}
              <div className="rounded-lg border border-slate-200 p-4 space-y-3">
                <div className="flex items-center justify-between">
                  <div>
                    <span className="text-sm font-medium text-slate-800">Min Free Memory (%)</span>
                    <p className="text-xs text-slate-500">
                      Exclude nodes below this free memory threshold
                    </p>
                  </div>
                  <button
                    type="button"
                    role="switch"
                    aria-checked={minFreeMemEnabled}
                    aria-label="Toggle Min Free Memory threshold"
                    onClick={() => {
                      const next = !minFreeMemEnabled;
                      setMinFreeMemEnabled(next);
                      if (next && !minFreeMemPercent) {
                        setMinFreeMemPercent(DEFAULT_MIN_FREE_MEMORY);
                      }
                    }}
                    className={`relative inline-flex h-6 w-11 shrink-0 cursor-pointer rounded-full border-2 border-transparent transition-colors ${
                      minFreeMemEnabled ? 'bg-brand' : 'bg-slate-200'
                    }`}
                  >
                    <span
                      className={`pointer-events-none inline-block h-5 w-5 transform rounded-full bg-white shadow transition ${
                        minFreeMemEnabled ? 'translate-x-5' : 'translate-x-0'
                      }`}
                    />
                  </button>
                </div>

                {minFreeMemEnabled && (
                  <div className="flex items-center gap-3 pt-1">
                    <input
                      id="min-free-memory-slider"
                      type="range"
                      min={1}
                      max={100}
                      value={minFreeMemPercent}
                      onChange={(e) => setMinFreeMemPercent(Number(e.target.value))}
                      aria-label="Min Free Memory percentage"
                      className="w-full accent-blue-600"
                    />
                    <span className="w-12 text-right text-sm font-semibold text-slate-700">
                      {minFreeMemPercent}%
                    </span>
                  </div>
                )}
              </div>
            </div>

            {/* Warning Banner */}
            <div className="flex items-start gap-3 rounded-lg border border-amber-200 bg-amber-50 p-3.5 text-xs text-amber-800">
              <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
              <p>
                Changes apply to future deployments only and will not affect already-deployed or
                running pipelines. If all nodes in this group are offline or fail these thresholds,
                the pipeline will fail immediately.
              </p>
            </div>
          </div>

          {/* Footer */}
          <div className="flex items-center justify-between border-t border-slate-200 px-6 py-4">
            <button
              type="button"
              onClick={handleResetToDefaults}
              disabled={submitting}
              className="text-sm font-medium text-slate-600 hover:text-slate-900 disabled:opacity-50"
            >
              Reset to Defaults
            </button>
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={onClose}
                disabled={submitting}
                className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={submitting || !hasChanges}
                className="rounded-lg bg-brand px-4 py-2 text-sm font-medium text-white hover:bg-brand-hover disabled:opacity-50"
              >
                {submitting ? 'Saving...' : 'Save Settings'}
              </button>
            </div>
          </div>
        </form>
      </div>
    </div>
  );
};

export default DeploymentGroupSettingsDrawer;
