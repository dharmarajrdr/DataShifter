import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { COLORS, FONT, BORDER_RADIUS as RADIUS, SPACING } from '../../../constants/design';
import { discardDlqEvent, getDlqCounts, getDlqEvents, reprocessDlqEvents } from '../../../services/dlqApi';
import { BarLoader, Button, ConfirmationModal, SkeletonLoader } from '../../common';
import { ServerErrorPage } from '../../../pages/ErrorPage';
import DlqDrawerHeader from './DlqDrawerHeader';
import DlqEventCard from './DlqEventCard';
import { TABS, isFailedStatus, isSucceededStatus } from './dlqUtils';

export const DlqDrawer = ({ open, onClose, pipelineId }) => {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  const [events, setEvents] = useState([]);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [tabCounts, setTabCounts] = useState({ ALL: 0, PENDING: 0, SUCCEEDED: 0, FAILED: 0 });
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [openMenuId, setOpenMenuId] = useState(null);
  const [expandedId, setExpandedId] = useState(null);
  const [showPayloadMap, setShowPayloadMap] = useState({});
  const [copiedId, setCopiedId] = useState(null);
  const [busyId, setBusyId] = useState(null);
  const [replayingAll, setReplayingAll] = useState(false);
  const [confirmReplayAll, setConfirmReplayAll] = useState(false);
  const [infoMessage, setInfoMessage] = useState(null);
  const [asyncReplaying, setAsyncReplaying] = useState(false);
  const prevAsyncReplayingRef = useRef(false);

  const rawTab = searchParams.get('dlqStatus');
  const activeTab = TABS.some((t) => t.key === rawTab) ? rawTab : 'ALL';
  const rawPage = parseInt(searchParams.get('dlqPage') || '1', 10);
  const page = Number.isFinite(rawPage) && rawPage >= 1 ? rawPage - 1 : 0;

  const setPage = (updater) => {
    const nextPage = typeof updater === 'function' ? updater(page) : updater;
    const clamped = Math.max(0, nextPage);
    setSearchParams((prev) => {
      const next = new URLSearchParams(prev);
      if (clamped > 0) next.set('dlqPage', String(clamped + 1));
      else next.delete('dlqPage');
      return next;
    });
  };

  const setActiveTab = (key) => {
    setSearchParams((prev) => {
      const next = new URLSearchParams(prev);
      next.delete('dlqPage');
      if (key && key !== 'ALL') next.set('dlqStatus', key);
      else next.delete('dlqStatus');
      return next;
    });
  };

  const loadEvents = useCallback(async () => {
    if (!pipelineId) return;
    setLoading(true);
    setError(null);
    try {
      const statusParam = activeTab === 'PENDING' ? 'PENDING' : activeTab === 'SUCCEEDED' ? 'REPROCESSED' : activeTab === 'FAILED' ? 'FAILED' : undefined;
      const data = await getDlqEvents(pipelineId, { page, size: 20, status: statusParam });
      if (data && Array.isArray(data.content)) {
        setEvents(data.content);
        setTotalPages(data.totalPages ?? 1);
        setTotalElements(data.totalElements ?? data.content.length);
      } else {
        const list = Array.isArray(data) ? data.filter((ev) => ev.status !== 'DISCARDED' && ev.status !== 'EXPIRED') : [];
        setEvents(list);
        setTotalPages(1);
        setTotalElements(list.length);
      }
    } catch (err) {
      setError(err?.message || 'Failed to load DLQ events');
    } finally {
      setLoading(false);
    }
  }, [pipelineId, page, activeTab]);

  const loadCounts = useCallback(async () => {
    if (!pipelineId) return;
    try {
      const counts = await getDlqCounts(pipelineId);
      setTabCounts({
        ALL: counts?.ALL ?? 0,
        PENDING: counts?.PENDING ?? 0,
        SUCCEEDED: counts?.SUCCEEDED ?? 0,
        FAILED: counts?.FAILED ?? 0,
      });
      const isReplaying = Boolean(counts?.replaying);
      setAsyncReplaying(isReplaying);
      if (isReplaying) {
        setInfoMessage(`Queued ${counts?.replayQueuedCount ?? 0} events for asynchronous replay in the background.`);
      }
    } catch {
      // Keep existing counts on transient failure
    }
  }, [pipelineId]);

  useEffect(() => {
    if (open) {
      loadEvents();
      setOpenMenuId(null);
    }
  }, [open, loadEvents]);

  useEffect(() => {
    if (open) {
      loadCounts();
    }
  }, [open, loadCounts]);

  useEffect(() => {
    if (!open || !asyncReplaying) return undefined;
    const timer = setInterval(() => {
      loadCounts();
    }, 3000);
    return () => clearInterval(timer);
  }, [open, asyncReplaying, loadCounts]);

  useEffect(() => {
    if (prevAsyncReplayingRef.current && !asyncReplaying) {
      loadEvents();
      setInfoMessage(null);
    }
    prevAsyncReplayingRef.current = asyncReplaying;
  }, [asyncReplaying, loadEvents]);

  const counts = tabCounts;
  const replayableCount = tabCounts.PENDING + tabCounts.FAILED;
  const isAsyncReplay = replayableCount >= 50;
  const isProcessing = replayingAll || busyId !== null || asyncReplaying;

  const filteredEvents = useMemo(() => {
    if (activeTab === 'ALL') return events;
    if (activeTab === 'SUCCEEDED') return events.filter((ev) => isSucceededStatus(ev.status));
    if (activeTab === 'FAILED') return events.filter((ev) => isFailedStatus(ev.status));
    return events.filter((ev) => !isSucceededStatus(ev.status) && !isFailedStatus(ev.status));
  }, [events, activeTab]);

  const replayableEvents = useMemo(() => events.filter((ev) => !isSucceededStatus(ev.status)), [events]);

  const handleReplayEvent = async (eventId) => {
    setOpenMenuId(null);
    setBusyId(eventId);
    setError(null);
    setInfoMessage(null);
    try {
      const res = await reprocessDlqEvents(pipelineId, [eventId]);
      if (res?.mode === 'ASYNC') {
        const count = res.queuedCount ?? res.totalEvents ?? 1;
        setInfoMessage(`Queued ${count} events for asynchronous replay in the background.`);
      }
      await Promise.all([loadEvents(), loadCounts()]);
    } catch (err) {
      setError(err?.message || 'Failed to replay event');
    } finally {
      setBusyId(null);
    }
  };

  const handleDeleteEvent = async (eventId) => {
    setOpenMenuId(null);
    setBusyId(eventId);
    setError(null);
    try {
      await discardDlqEvent(pipelineId, eventId);
      await Promise.all([loadEvents(), loadCounts()]);
    } catch (err) {
      setError(err?.message || 'Failed to delete event');
    } finally {
      setBusyId(null);
    }
  };

  const handleReplayAll = async () => {
    setConfirmReplayAll(false);
    if (totalElements === 0) return;
    setReplayingAll(true);
    setError(null);
    setInfoMessage(null);
    try {
      const res = await reprocessDlqEvents(pipelineId, null);
      if (res?.mode === 'ASYNC') {
        const count = res.queuedCount ?? res.totalEvents ?? replayableCount;
        setInfoMessage(`Queued ${count} events for asynchronous replay in the background.`);
      }
      await Promise.all([loadEvents(), loadCounts()]);
    } catch (err) {
      setError(err?.message || 'Failed to replay DLQ events');
    } finally {
      setReplayingAll(false);
    }
  };

  if (!open) return null;

  return error ? <ServerErrorPage error={error} /> : (
    <>
      <div onClick={onClose} style={{ position: 'fixed', inset: 0, backgroundColor: 'rgba(15, 23, 42, 0.35)', backdropFilter: 'blur(3px)', zIndex: 1000 }} />
      <div style={{ position: 'fixed', top: 0, right: 0, bottom: 0, width: 'min(560px, 92vw)', backgroundColor: COLORS.surface || '#ffffff', boxShadow: '-8px 0 24px rgba(15, 23, 42, 0.14)', zIndex: 1001, display: 'flex', flexDirection: 'column', borderLeft: `1px solid ${COLORS.border.light}` }}>
        <DlqDrawerHeader
          totalElements={totalElements}
          replayableCount={replayableCount}
          replayingAll={isProcessing}
          loading={loading}
          activeTab={activeTab}
          counts={counts}
          onTabChange={setActiveTab}
          onReplayAllClick={() => setConfirmReplayAll(true)}
          onClose={onClose}
        />

        {infoMessage && (
          <div style={{ margin: `${SPACING.sm} ${SPACING.lg} 0`, padding: `${SPACING.xs} ${SPACING.sm}`, borderRadius: RADIUS.sm, backgroundColor: '#eff6ff', color: '#1d4ed8', fontSize: FONT.size.xs, border: '1px solid #bfdbfe' }}>
            {infoMessage}
          </div>
        )}

        <div style={{ flex: 1, overflowY: 'auto', padding: SPACING.lg }}>
          {loading ? (
            <div style={{ display: 'flex', flexDirection: 'column', gap: SPACING.sm }}>
              <BarLoader />
              <SkeletonLoader rows={4} height={72} />
            </div>
          ) : error ? null : filteredEvents.length === 0 ? (
            <div style={{ textAlign: 'center', padding: SPACING.xl, color: COLORS.text.tertiary, fontSize: FONT.size.sm }}>
              No DLQ events in this view.
            </div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: SPACING.sm }}>
              {filteredEvents.map((ev) => (
                <DlqEventCard
                  key={ev.id}
                  ev={ev}
                  isExpanded={expandedId === ev.id}
                  isMenuOpen={openMenuId === ev.id}
                  isBusy={isProcessing}
                  showPayload={Boolean(showPayloadMap[ev.id])}
                  isCopied={copiedId === ev.id}
                  onToggleExpand={() => setExpandedId(expandedId === ev.id ? null : ev.id)}
                  onToggleMenu={() => setOpenMenuId(openMenuId === ev.id ? null : ev.id)}
                  onTogglePayload={() => setShowPayloadMap((prev) => ({ ...prev, [ev.id]: !prev[ev.id] }))}
                  onCopyPayload={(text) => {
                    navigator.clipboard?.writeText(text);
                    setCopiedId(ev.id);
                    setTimeout(() => setCopiedId((prev) => (prev === ev.id ? null : prev)), 1500);
                  }}
                  onViewError={() =>
                    navigate(`/pipelines/${pipelineId}/errors?errorId=${ev.errorId}`)
                  }
                  onReplay={() => handleReplayEvent(ev.id)}
                  onDelete={() => handleDeleteEvent(ev.id)}
                />
              ))}
            </div>
          )}
        </div>

        {!loading && totalPages > 1 && (
          <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', padding: `${SPACING.sm} ${SPACING.lg}`, borderTop: `1px solid ${COLORS.border.light}`, backgroundColor: COLORS.background?.secondary || '#f8fafc', fontSize: FONT.size.xs, color: COLORS.text.secondary }}>
            <span>Page {page + 1} of {totalPages} ({totalElements} events)</span>
            <div style={{ display: 'flex', gap: SPACING.xs }}>
              <Button variant="secondary" size="sm" disabled={page === 0} onClick={() => setPage((p) => Math.max(0, p - 1))}>Previous</Button>
              <Button variant="secondary" size="sm" disabled={page + 1 >= totalPages} onClick={() => setPage((p) => p + 1)}>Next</Button>
            </div>
          </div>
        )}
      </div>

      <ConfirmationModal
        isOpen={confirmReplayAll}
        title="Replay All DLQ Events"
        message={
          <>
            <p style={{ margin: '0 0 10px' }}>
              Are you sure you want to replay all <strong>{replayableCount}</strong> pending/failed DLQ event{replayableCount !== 1 ? 's' : ''}?
            </p>
            <p style={{ margin: '0 0 10px', fontSize: '12px', color: COLORS.text.secondary }}>
              {isAsyncReplay
                ? 'This replay will run asynchronously in the background because there are 50 or more events.'
                : 'This replay will run synchronously because there are fewer than 50 events.'}
            </p>
            <div style={{ padding: '8px 10px', borderLeft: '3px solid #4F46E5', backgroundColor: '#EEF2FF', borderRadius: 4, fontSize: '12px', color: '#312E81' }}>
              <strong>Note:</strong> Already succeeded events will be skipped.
            </div>
          </>
        }
        onClose={() => setConfirmReplayAll(false)}
        actions={[
          { label: 'Cancel', variant: 'secondary', onClick: () => setConfirmReplayAll(false) },
          { label: 'Replay All', variant: 'primary', onClick: handleReplayAll },
        ]}
      />
    </>
  );
};

export default DlqDrawer;
