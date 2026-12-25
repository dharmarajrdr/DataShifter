import { useCallback, useEffect, useState } from 'react';
import {
  clearDlqEvents,
  discardDlqEvent,
  getDlqEvents,
  reprocessDlqEvents,
} from '../../../services/dlqApi';
import { Badge, Button, SpinnerLoader } from '../../common';

const formatPayload = (payloadJson) => {
  if (payloadJson == null) return '';
  if (typeof payloadJson === 'string') {
    try {
      return JSON.stringify(JSON.parse(payloadJson), null, 2);
    } catch {
      return payloadJson;
    }
  }
  return JSON.stringify(payloadJson, null, 2);
};

export const DlqEventsPanel = ({ pipelineId }) => {
  const [events, setEvents] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [busyId, setBusyId] = useState(null);
  const [clearing, setClearing] = useState(false);
  const [inspectedEvent, setInspectedEvent] = useState(null);

  const loadEvents = useCallback(async () => {
    if (!pipelineId) return;
    setLoading(true);
    setError(null);
    try {
      const data = await getDlqEvents(pipelineId);
      setEvents(Array.isArray(data) ? data : []);
    } catch (err) {
      setError(err?.message || 'Failed to load DLQ events');
    } finally {
      setLoading(false);
    }
  }, [pipelineId]);

  useEffect(() => {
    loadEvents();
  }, [loadEvents]);

  const handleReprocess = async (eventId) => {
    setBusyId(eventId);
    try {
      await reprocessDlqEvents(pipelineId, [eventId]);
      await loadEvents();
    } catch (err) {
      setError(err?.message || 'Failed to reprocess DLQ event');
    } finally {
      setBusyId(null);
    }
  };

  const handleDiscard = async (eventId) => {
    setBusyId(eventId);
    try {
      await discardDlqEvent(pipelineId, eventId);
      await loadEvents();
    } catch (err) {
      setError(err?.message || 'Failed to discard DLQ event');
    } finally {
      setBusyId(null);
    }
  };

  const handleClear = async () => {
    setClearing(true);
    try {
      await clearDlqEvents(pipelineId);
      setInspectedEvent(null);
      await loadEvents();
    } catch (err) {
      setError(err?.message || 'Failed to clear DLQ');
    } finally {
      setClearing(false);
    }
  };

  if (loading) {
    return (
      <div className="p-6 flex items-center justify-center">
        <SpinnerLoader />
      </div>
    );
  }

  return (
    <div className="bg-white border border-slate-200 rounded-xl p-6 shadow-xs">
      <div className="flex items-center justify-between mb-4">
        <div>
          <h3 className="text-base font-semibold text-slate-900">Dead Letter Queue Events</h3>
          <p className="text-xs text-slate-500">
            Inspect failed records, reprocess them, or discard/clear the queue.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <Button variant="secondary" onClick={loadEvents} disabled={clearing}>
            Refresh
          </Button>
          <Button
            variant="danger"
            onClick={handleClear}
            disabled={clearing || events.length === 0}
          >
            {clearing ? 'Clearing...' : 'Clear DLQ'}
          </Button>
        </div>
      </div>

      {error && (
        <div className="mb-4 p-3 rounded-lg bg-red-50 border border-red-200 text-xs text-red-700">
          {error}
        </div>
      )}

      {events.length === 0 ? (
        <div className="py-10 text-center text-sm text-slate-500">
          No DLQ events found.
        </div>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse text-sm">
            <thead>
              <tr className="border-b border-slate-200 text-xs text-slate-500 uppercase">
                <th className="py-2 pr-4">Source Table</th>
                <th className="py-2 pr-4">Target Table</th>
                <th className="py-2 pr-4">Error Message</th>
                <th className="py-2 pr-4">Status</th>
                <th className="py-2 pr-4">Retries</th>
                <th className="py-2 pr-4">Created At</th>
                <th className="py-2 text-right">Actions</th>
              </tr>
            </thead>
            <tbody>
              {events.map((evt) => {
                const isBusy = busyId === evt.id || clearing;
                return (
                  <tr key={evt.id} className="border-b border-slate-100 last:border-none">
                    <td className="py-2.5 pr-4 font-mono text-xs text-slate-800">{evt.sourceTable}</td>
                    <td className="py-2.5 pr-4 font-mono text-xs text-slate-800">{evt.targetTable}</td>
                    <td className="py-2.5 pr-4 text-xs text-red-600 max-w-xs truncate" title={evt.errorMessage}>
                      {evt.errorMessage}
                    </td>
                    <td className="py-2.5 pr-4">
                      <Badge>{evt.status}</Badge>
                    </td>
                    <td className="py-2.5 pr-4 text-xs text-slate-700">{evt.retryCount ?? 0}</td>
                    <td className="py-2.5 pr-4 text-xs text-slate-500">
                      {evt.createdAt ? new Date(evt.createdAt).toLocaleString() : '-'}
                    </td>
                    <td className="py-2.5 text-right space-x-2 whitespace-nowrap">
                      <Button
                        variant="secondary"
                        size="sm"
                        onClick={() =>
                          setInspectedEvent((prev) => (prev?.id === evt.id ? null : evt))
                        }
                      >
                        {inspectedEvent?.id === evt.id ? 'Hide Payload' : 'Inspect'}
                      </Button>
                      <Button
                        variant="primary"
                        size="sm"
                        disabled={isBusy}
                        onClick={() => handleReprocess(evt.id)}
                      >
                        Reprocess
                      </Button>
                      <Button
                        variant="danger"
                        size="sm"
                        disabled={isBusy}
                        onClick={() => handleDiscard(evt.id)}
                      >
                        Discard
                      </Button>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      {inspectedEvent && (
        <div className="mt-4 p-4 rounded-lg bg-slate-50 border border-slate-200">
          <div className="flex items-center justify-between mb-2">
            <span className="text-xs font-semibold text-slate-700">
              Payload (Read-Only) — {inspectedEvent.sourceTable} → {inspectedEvent.targetTable}
            </span>
            <Button variant="secondary" size="sm" onClick={() => setInspectedEvent(null)}>
              Close
            </Button>
          </div>
          <pre
            data-testid="dlq-payload-viewer"
            className="text-xs font-mono bg-white p-3 rounded border border-slate-200 overflow-x-auto max-h-64 text-slate-800"
          >
            {formatPayload(inspectedEvent.payloadJson)}
          </pre>
        </div>
      )}
    </div>
  );
};

export default DlqEventsPanel;
