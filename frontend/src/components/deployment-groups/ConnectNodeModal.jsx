import { useEffect, useState } from 'react';
import { X } from 'lucide-react';

export const ConnectNodeModal = ({
  isOpen,
  onClose,
  onSubmit,
  submitting = false,
}) => {
  const [name, setName] = useState('');
  const [host, setHost] = useState('');
  const [port, setPort] = useState('8081');
  const [authToken, setAuthToken] = useState('');
  const [validationError, setValidationError] = useState('');

  useEffect(() => {
    if (!isOpen) return;
    setName('');
    setHost('');
    setPort('8081');
    setAuthToken('');
    setValidationError('');
  }, [isOpen]);

  if (!isOpen) return null;

  const handleSubmit = (e) => {
    e.preventDefault();
    const trimmedName = name.trim();
    const trimmedHost = host.trim();
    const parsedPort = Number(port);
    if (!trimmedName || !trimmedHost) {
      setValidationError('Node name and host/IP are required.');
      return;
    }
    if (!Number.isInteger(parsedPort) || parsedPort < 1 || parsedPort > 65535) {
      setValidationError('Port must be a valid number between 1 and 65535.');
      return;
    }
    setValidationError('');
    onSubmit({
      name: trimmedName,
      host: trimmedHost,
      port: parsedPort,
      authToken: authToken.trim(),
    });
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="connect-node-modal-title"
      data-testid="connect-node-modal"
    >
      <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-xl dark:border-slate-700 dark:bg-slate-900">
        <div className="mb-4 flex items-center justify-between">
          <h2 id="connect-node-modal-title" className="text-lg font-semibold text-slate-900 dark:text-white">
            Connect Worker Node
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
            <label htmlFor="node-name-input" className="mb-1 block text-sm font-medium text-slate-700 dark:text-slate-300">
              Node Name
            </label>
            <input
              id="node-name-input"
              type="text"
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="e.g. worker-eu-1"
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-500 focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-white"
            />
          </div>

          <div className="grid grid-cols-3 gap-3">
            <div className="col-span-2">
              <label htmlFor="node-host-input" className="mb-1 block text-sm font-medium text-slate-700 dark:text-slate-300">
                IP / Host
              </label>
              <input
                id="node-host-input"
                type="text"
                value={host}
                onChange={(e) => setHost(e.target.value)}
                placeholder="10.0.1.25"
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-500 focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />
            </div>
            <div>
              <label htmlFor="node-port-input" className="mb-1 block text-sm font-medium text-slate-700 dark:text-slate-300">
                Port
              </label>
              <input
                id="node-port-input"
                type="number"
                value={port}
                onChange={(e) => setPort(e.target.value)}
                placeholder="8081"
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-500 focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-white"
              />
            </div>
          </div>

          <div>
            <label htmlFor="node-token-input" className="mb-1 block text-sm font-medium text-slate-700 dark:text-slate-300">
              Auth Token
            </label>
            <input
              id="node-token-input"
              type="password"
              value={authToken}
              onChange={(e) => setAuthToken(e.target.value)}
              placeholder="Optional worker auth token"
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-500 focus:outline-none dark:border-slate-700 dark:bg-slate-800 dark:text-white"
            />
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
              {submitting ? 'Connecting...' : 'Connect Node'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};

export default ConnectNodeModal;
