import { useEffect, useState } from 'react';
import { X } from 'lucide-react';

export const DeploymentGroupModal = ({
  isOpen,
  onClose,
  onSubmit,
  initialGroup = null,
  workerNodes = [],
  submitting = false,
}) => {
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [communicationMode, setCommunicationMode] = useState('PULL');
  const [selectedNodeIds, setSelectedNodeIds] = useState([]);
  const [validationError, setValidationError] = useState('');

  useEffect(() => {
    if (!isOpen) return;
    if (initialGroup) {
      setName(initialGroup.name || '');
      setDescription(initialGroup.description || '');
      setCommunicationMode(initialGroup.communicationMode || 'PULL');
      setSelectedNodeIds(Array.isArray(initialGroup.nodeIds) ? initialGroup.nodeIds : []);
    } else {
      setName('');
      setDescription('');
      setCommunicationMode('PULL');
      setSelectedNodeIds([]);
    }
    setValidationError('');
  }, [isOpen, initialGroup]);

  if (!isOpen) return null;

  const toggleNode = (nodeId) => {
    setSelectedNodeIds((prev) =>
      prev.includes(nodeId) ? prev.filter((id) => id !== nodeId) : [...prev, nodeId]
    );
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    const trimmedName = name.trim();
    if (!trimmedName) {
      setValidationError('Group name is required.');
      return;
    }
    if (selectedNodeIds.length === 0) {
      setValidationError('Select at least one worker node.');
      return;
    }
    setValidationError('');
    onSubmit({
      name: trimmedName,
      description: description.trim(),
      communicationMode,
      nodeIds: selectedNodeIds,
    });
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="deployment-group-modal-title"
      data-testid="deployment-group-modal"
    >
      <div className="w-full max-w-lg rounded-xl border border-slate-200 bg-white p-6 shadow-xl dark:border-slate-700 dark:bg-slate-900">
        <div className="mb-4 flex items-center justify-between">
          <h2 id="deployment-group-modal-title" className="text-lg font-semibold text-slate-900 dark:text-white">
            {initialGroup ? 'Edit Deployment Group' : 'New Deployment Group'}
          </h2>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close modal"
            className="rounded-lg p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600 dark:hover:bg-slate-800"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="space-y-4">
          {validationError && (
            <div className="rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-700 dark:border-red-800 dark:bg-red-950/40 dark:text-red-300">
              {validationError}
            </div>
          )}

          <div>
            <label htmlFor="group-name-input" className="mb-1 block text-sm font-medium text-slate-700 dark:text-slate-300">
              Group Name
            </label>
            <input
              id="group-name-input"
              type="text"
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="e.g. ABC"
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-500 focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-white"
            />
          </div>

          <div>
            <label htmlFor="group-description-input" className="mb-1 block text-sm font-medium text-slate-700 dark:text-slate-300">
              Description
            </label>
            <input
              id="group-description-input"
              type="text"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Optional description"
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-500 focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-white"
            />
          </div>

          <div>
            <label htmlFor="group-comm-mode" className="mb-1 block text-sm font-medium text-slate-700 dark:text-slate-300">
              Communication Mode
            </label>
            <select
              id="group-comm-mode"
              value={communicationMode}
              onChange={(e) => setCommunicationMode(e.target.value)}
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-500 focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-white"
            >
              <option value="PULL">PULL</option>
              <option value="PUSH">PUSH</option>
            </select>
          </div>

          <div>
            <span className="mb-2 block text-sm font-medium text-slate-700 dark:text-slate-300">
              Select Worker Nodes ({selectedNodeIds.length} selected)
            </span>
            {workerNodes.length === 0 ? (
              <p className="text-sm text-slate-500 dark:text-slate-400">
                No worker nodes registered yet. Connect a node first.
              </p>
            ) : (
              <div className="max-h-44 space-y-2 overflow-y-auto rounded-lg border border-slate-200 p-2 dark:border-slate-700">
                {workerNodes.map((node) => (
                  <label
                    key={node.id}
                    className="flex cursor-pointer items-center justify-between rounded-md px-2 py-1.5 hover:bg-slate-50 dark:hover:bg-slate-800"
                  >
                    <div className="flex items-center gap-2">
                      <input
                        type="checkbox"
                        checked={selectedNodeIds.includes(node.id)}
                        onChange={() => toggleNode(node.id)}
                        className="h-4 w-4 rounded border-slate-300 text-blue-600 focus:ring-blue-500"
                      />
                      <span className="text-sm font-medium text-slate-800 dark:text-slate-200">
                        {node.name}
                      </span>
                    </div>
                    <span className="text-xs text-slate-500 dark:text-slate-400">
                      {node.host}:{node.port}
                    </span>
                  </label>
                ))}
              </div>
            )}
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={onClose}
              className="rounded-lg border border-slate-300 px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-300 dark:hover:bg-slate-800"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-50"
            >
              {submitting ? 'Saving...' : initialGroup ? 'Save Changes' : 'Create Group'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};

export default DeploymentGroupModal;
