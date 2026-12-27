import { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { COLORS, FONT, BORDER_RADIUS as RADIUS, SPACING } from '../../../constants/design';
import { discardDlqEvent, getDlqEvents, reprocessDlqEvents } from '../../../services/dlqApi';
import { BarLoader, Button, ConfirmationModal, SkeletonLoader } from '../../common';
import DlqDrawerHeader from './DlqDrawerHeader';
import DlqEventCard from './DlqEventCard';
import { TABS, isFailedStatus, isSucceededStatus } from './dlqUtils';

export const DlqDrawer = ({ open, onClose, pipelineId }) => {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  const [events, setEvents] = useState([]);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [openMenuId, setOpenMenuId] = useState(null);
  const [expandedId, setExpandedId] = useState(null);
  const [showPayloadMap, setShowPayloadMap] = useState({});
  const [copiedId, setCopiedId] = useState(null);
  const [busyId, setBusyId] = useState(null);
  const [replayingAll, setReplayingAll] = useState(false);
  const [confirmReplayAll, setConfirmReplayAll] = useState(false);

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
      const statusParam = activeTab === 'PENDING' ? 'PENDING' : activeTab === 'SUCCEEDED' ? 'REPROCESSED' : undefined;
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

  useEffect(() => {
    if (open) {
      loadEvents();
      setOpenMenuId(null);
    }
  }, [open, loadEvents]);

  const counts = useMemo(() => {
    let succeeded = 0, failed = 0, pending = 0;
    events.forEach((ev) => {
      if (isSucceededStatus(ev.status)) succeeded += 1;
      else if (isFailedStatus(ev.status)) failed += 1;
      else pending += 1;
    });
    return { ALL: events.length, PENDING: pending, SUCCEEDED: succeeded, FAILED: failed };
  }, [events]);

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
    try {
      await reprocessDlqEvents(pipelineId, [eventId]);
      await loadEvents();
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
      await loadEvents();
    } catch (err) {
      setError(err?.message || 'Failed to delete event');
    } finally {
      setBusyId(null);
    }
  };

  const handleReplayAll = async () => {
    setConfirmReplayAll(false);
    if (replayableEvents.length === 0) return;
    setReplayingAll(true);
    setError(null);
    try {
      await reprocessDlqEvents(pipelineId, replayableEvents.map((ev) => ev.id));
      await loadEvents();
    } catch (err) {
      setError(err?.message || 'Failed to replay DLQ events');
    } finally {
      setReplayingAll(false);
    }
  };

  if (!open) return null;

  return (
    <>
      <div onClick={onClose} style={{ position: 'fixed', inset: 0, backgroundColor: 'rgba(15, 23, 42, 0.35)', backdropFilter: 'blur(3px)', zIndex: 1000 }} />
      <div style={{ position: 'fixed', top: 0, right: 0, bottom: 0, width: 'min(560px, 92vw)', backgroundColor: COLORS.surface || '#ffffff', boxShadow: '-8px 0 24px rgba(15, 23, 42, 0.14)', zIndex: 1001, display: 'flex', flexDirection: 'column', borderLeft: `1px solid ${COLORS.border.light}` }}>
        <DlqDrawerHeader
          totalElements={totalElements}
          replayableCount={replayableEvents.length}
          replayingAll={replayingAll}
          loading={loading}
          activeTab={activeTab}
          counts={counts}
          onTabChange={setActiveTab}
          onReplayAllClick={() => setConfirmReplayAll(true)}
          onClose={onClose}
        />

        {error && (
          <div style={{ margin: `${SPACING.sm} ${SPACING.lg} 0`, padding: `${SPACING.xs} ${SPACING.sm}`, borderRadius: RADIUS.sm, backgroundColor: '#fef2f2', color: '#b91c1c', fontSize: FONT.size.xs, border: '1px solid #fecaca' }}>
            {error}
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
                  isBusy={busyId === ev.id}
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
        message={`Are you sure you want to replay ${replayableEvents.length} pending/failed DLQ event${replayableEvents.length !== 1 ? 's' : ''}? Already succeeded events will be skipped.`}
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
