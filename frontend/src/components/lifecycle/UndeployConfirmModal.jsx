import React from 'react';

export const UndeployConfirmModal = ({
  isOpen,
  onClose,
  onConfirm,
  entityName = '',
  loading = false,
}) => {
  if (!isOpen) return null;

  return (
    <div
      id="undeploy-modal-backdrop"
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="undeploy-modal-title"
    >
      <div className="bg-white rounded-xl border border-slate-200 shadow-xl w-full max-w-md overflow-hidden">
        <div className="px-5 py-4 border-b border-slate-200 flex items-center justify-between">
          <h2 id="undeploy-modal-title" className="text-base font-semibold text-slate-900">
            Undeploy {entityName ? `"${entityName}"` : 'Resource'}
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

        <div className="p-5 flex flex-col gap-4">
          <p className="text-sm text-slate-700">
            The checkpoints will be cleared. Do you want to clear the checkpoints and undeploy?
          </p>

          <div className="flex items-center justify-end gap-2 pt-2 border-t border-slate-100">
            <button
              id="undeploy-modal-cancel"
              type="button"
              onClick={onClose}
              disabled={loading}
              className="px-4 py-2 rounded-lg border border-slate-300 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
            >
              Cancel
            </button>
            <button
              id="undeploy-modal-confirm"
              type="button"
              onClick={onConfirm}
              disabled={loading}
              className="px-4 py-2 rounded-lg bg-red-600 hover:bg-red-700 text-white text-xs font-semibold disabled:opacity-50"
            >
              {loading ? 'Undeploying...' : 'Clear Checkpoints & Undeploy'}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};

export default UndeployConfirmModal;
