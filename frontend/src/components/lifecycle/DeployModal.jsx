import React, { useEffect, useState } from 'react';
import { getDeploymentGroups } from '../../services/deploymentGroupApi';

export const DeployModal = ({
  isOpen,
  onClose,
  onConfirm,
  lastDeploymentGroupId = '',
  entityName = '',
  loading = false,
}) => {
  const [groups, setGroups] = useState([]);
  const [selectedGroupId, setSelectedGroupId] = useState(lastDeploymentGroupId || '');
  const [fetching, setFetching] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!isOpen) return;
    let cancelled = false;
    setError('');
    setFetching(true);

    getDeploymentGroups()
      .then((res) => {
        if (cancelled) return;
        const list = Array.isArray(res) ? res : res?.groups || [];
        setGroups(list);
        if (lastDeploymentGroupId && list.some((g) => g.id === lastDeploymentGroupId)) {
          setSelectedGroupId(lastDeploymentGroupId);
        } else if (list.length > 0) {
          setSelectedGroupId(list[0].id);
        } else {
          setSelectedGroupId('');
        }
      })
      .catch((err) => {
        if (!cancelled) {
          setError(err?.message || 'Failed to load deployment groups');
        }
      })
      .finally(() => {
        if (!cancelled) setFetching(false);
      });

    return () => {
      cancelled = true;
    };
  }, [isOpen, lastDeploymentGroupId]);

  if (!isOpen) return null;

  const handleSubmit = (e) => {
    e.preventDefault();
    if (!selectedGroupId) return;
    onConfirm?.(selectedGroupId);
  };

  return (
    <div
      id="deploy-modal-backdrop"
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="deploy-modal-title"
    >
      <div className="bg-white rounded-xl border border-slate-200 shadow-xl w-full max-w-md overflow-hidden">
        <div className="px-5 py-4 border-b border-slate-200 flex items-center justify-between">
          <h2 id="deploy-modal-title" className="text-base font-semibold text-slate-900">
            Deploy {entityName ? `"${entityName}"` : 'Resource'}
          </h2>
          <button
            type="button"
            onClick={onClose}
            disabled={loading}
            aria-label="Close"
            className="text-slate-400 hover:text-slate-600 text-sm p-1 rounded"
          >
            <i className="fa-solid fa-xmark" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-5 flex flex-col gap-4">
          {error && (
            <div className="text-xs text-red-700 bg-red-50 border border-red-200 rounded-lg px-3 py-2">
              {error}
            </div>
          )}

          <div className="flex flex-col gap-1.5">
            <label htmlFor="deploy-group-select" className="text-xs font-semibold text-slate-700">
              Deployment Group
            </label>
            <select
              id="deploy-group-select"
              value={selectedGroupId}
              onChange={(e) => setSelectedGroupId(e.target.value)}
              disabled={fetching || loading || groups.length === 0}
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-indigo-500 disabled:bg-slate-50"
            >
              {fetching ? (
                <option value="">Loading deployment groups...</option>
              ) : groups.length === 0 ? (
                <option value="">No deployment groups available</option>
              ) : (
                [...groups]
                  .sort((a, b) => {
                    const aDef = Boolean(a.isDefault || a.default || a.name?.toLowerCase() === 'default');
                    const bDef = Boolean(b.isDefault || b.default || b.name?.toLowerCase() === 'default');
                    if (aDef !== bDef) return aDef ? -1 : 1;
                    return (a.name || '').localeCompare(b.name || '');
                  })
                  .map((g) => (
                  <option key={g.id} value={g.id}>
                    {g.name}
                  </option>
                ))
              )}
            </select>
          </div>

          <div className="flex items-center justify-end gap-2 pt-2 border-t border-slate-100">
            <button
              id="deploy-modal-cancel"
              type="button"
              onClick={onClose}
              disabled={loading}
              className="px-4 py-2 rounded-lg border border-slate-300 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
            >
              Cancel
            </button>
            <button
              id="deploy-modal-confirm"
              type="submit"
              disabled={!selectedGroupId || fetching || loading}
              className="px-4 py-2 rounded-lg bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-semibold disabled:opacity-50"
            >
              {loading ? 'Deploying...' : 'Confirm Deploy'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};

export default DeployModal;
