import { CheckCircle2, ChevronDown, ChevronUp, Clock, ExternalLink, MoreVertical, RefreshCw, Trash2, X, XCircle } from 'lucide-react';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { COLORS, FONT, BORDER_RADIUS as RADIUS, SPACING } from '../../../constants/design';
import {
  discardDlqEvent,
  getDlqEvents,
  reprocessDlqEvents,
} from '../../../services/dlqApi';
import { BarLoader, Button, ConfirmationModal, SkeletonLoader } from '../../common';

const isSucceededStatus = (status) => {
  const s = (status || '').toUpperCase();
  return s === 'REPROCESSED' || s === 'SUCCEEDED' || s === 'SUCCESS';
};

const isFailedStatus = (status) => {
  const s = (status || '').toUpperCase();
  return s === 'FAILED' || s === 'REPROCESS_FAILED' || s === 'ERROR';
};

const TABS = [
  { key: 'ALL', label: 'All' },
  { key: 'PENDING', label: 'Yet to Replay' },
  { key: 'SUCCEEDED', label: 'Succeeded' },
  { key: 'FAILED', label: 'Failed' },
];

export const DlqDrawer = ({ open, onClose, pipelineId }) => {
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();
  const [events, setEvents] = useState([]);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const rawTab = searchParams.get('dlqStatus');
  const activeTab = TABS.some((t) => t.key === rawTab) ? rawTab : 'ALL';
  const rawPage = parseInt(searchParams.get('dlqPage') || '1', 10);
  const page = Number.isFinite(rawPage) && rawPage >= 1 ? rawPage - 1 : 0;
  const setPage = (updater) => {
    const nextPage = typeof updater === 'function' ? updater(page) : updater;
    const clamped = Math.max(0, nextPage);
    setSearchParams((prev) => {
      const next = new URLSearchParams(prev);
      if (clamped > 0) {
        next.set('dlqPage', String(clamped + 1));
      } else {
        next.delete('dlqPage');
      }
      return next;
    });
  };
  const setActiveTab = (key) => {
    setSearchParams((prev) => {
      const next = new URLSearchParams(prev);
      next.delete('dlqPage');
      if (key && key !== 'ALL') {
        next.set('dlqStatus', key);
      } else {
        next.delete('dlqStatus');
      }
      return next;
    });
  };
  const [openMenuId, setOpenMenuId] = useState(null);
  const [expandedId, setExpandedId] = useState(null);
  const [showPayloadMap, setShowPayloadMap] = useState({});
  const [busyId, setBusyId] = useState(null);
  const [replayingAll, setReplayingAll] = useState(false);
  const [confirmReplayAll, setConfirmReplayAll] = useState(false);

  const loadEvents = useCallback(async () => {
    if (!pipelineId) return;
    setLoading(true);
    setError(null);
    try {
      const statusParam =
        activeTab === 'PENDING'
          ? 'PENDING'
          : activeTab === 'SUCCEEDED'
            ? 'REPROCESSED'
            : undefined;
      const data = await getDlqEvents(pipelineId, { page, size: 20, status: statusParam });
      if (data && Array.isArray(data.content)) {
        setEvents(data.content);
        setTotalPages(data.totalPages ?? 1);
        setTotalElements(data.totalElements ?? data.content.length);
      } else {
        const list = Array.isArray(data)
          ? data.filter((ev) => ev.status !== 'DISCARDED' && ev.status !== 'EXPIRED')
          : [];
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
    let succeeded = 0;
    let failed = 0;
    let pending = 0;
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

  const replayableEvents = useMemo(
    () => events.filter((ev) => !isSucceededStatus(ev.status)),
    [events]
  );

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
      await reprocessDlqEvents(
        pipelineId,
        replayableEvents.map((ev) => ev.id)
      );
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
      {/* Backdrop */}
      <div
        onClick={onClose}
        style={{
          position: 'fixed',
          inset: 0,
          backgroundColor: 'rgba(15, 23, 42, 0.35)',
          backdropFilter: 'blur(3px)',
          zIndex: 1000,
        }}
      />

      {/* Drawer */}
      <div
        style={{
          position: 'fixed',
          top: 0,
          right: 0,
          bottom: 0,
          width: 'min(560px, 92vw)',
          backgroundColor: COLORS.surface || '#ffffff',
          boxShadow: '-8px 0 24px rgba(15, 23, 42, 0.14)',
          zIndex: 1001,
          display: 'flex',
          flexDirection: 'column',
          borderLeft: `1px solid ${COLORS.border.light}`,
        }}
      >
        {/* Header */}
        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            padding: `${SPACING.md} ${SPACING.lg}`,
            borderBottom: `1px solid ${COLORS.border.light}`,
          }}
        >
          <div>
            <h3 style={{ margin: 0, fontSize: FONT.size.lg, fontWeight: 600, color: COLORS.text.primary }}>
              Dead Letter Queue (DLQ)
            </h3>
            <span style={{ fontSize: FONT.size.xs, color: COLORS.text.tertiary }}>
              {totalElements} event{totalElements !== 1 ? 's' : ''}
            </span>
          </div>

          <div style={{ display: 'flex', alignItems: 'center', gap: SPACING.xs }}>
            <Button
              variant="primary"
              size="s"
              disabled={replayableEvents.length === 0 || replayingAll || loading}
              onClick={() => setConfirmReplayAll(true)}
            >
              <RefreshCw size={13} style={{ marginRight: 4 }} />
              {replayingAll ? 'Replaying...' : `Replay All (${replayableEvents.length})`}
            </Button>
            <button
              type="button"
              onClick={onClose}
              aria-label="Close DLQ drawer"
              style={{
                background: 'transparent',
                border: 'none',
                cursor: 'pointer',
                padding: 6,
                borderRadius: RADIUS.sm,
                color: COLORS.text.secondary,
                display: 'flex',
                alignItems: 'center',
              }}
            >
              <X size={18} />
            </button>
          </div>
        </div>

        {/* Filter Tabs */}
        {!loading && (
        <div
          style={{
            display: 'flex',
            gap: SPACING.xs,
            padding: `${SPACING.sm} ${SPACING.lg}`,
            borderBottom: `1px solid ${COLORS.border.light}`,
            backgroundColor: COLORS.background || '#f8fafc',
          }}
        >
          {TABS.map((tab) => {
            const isActive = activeTab === tab.key;
            return (
              <button
                key={tab.key}
                type="button"
                onClick={() => setActiveTab(tab.key)}
                style={{
                  padding: '6px 12px',
                  fontSize: FONT.size.xs,
                  fontWeight: isActive ? 600 : 500,
                  borderRadius: RADIUS.sm,
                  border: `1px solid ${isActive ? COLORS.brand.primary : COLORS.border.light}`,
                  backgroundColor: isActive ? COLORS.brand.primary : '#ffffff',
                  color: isActive ? '#fff' : COLORS.text.secondary,
                  cursor: 'pointer',
                }}
              >
                {tab.label} ({counts[tab.key]})
              </button>
            );
          })}
        </div>
        )}

        {/* Error Banner */}
        {error && (
          <div
            style={{
              margin: `${SPACING.sm} ${SPACING.lg} 0`,
              padding: `${SPACING.xs} ${SPACING.sm}`,
              borderRadius: RADIUS.sm,
              backgroundColor: '#fef2f2',
              color: '#b91c1c',
              fontSize: FONT.size.xs,
              border: '1px solid #fecaca',
            }}
          >
            {error}
          </div>
        )}

        {/* Body */}
        <div style={{ flex: 1, overflowY: 'auto', padding: SPACING.lg }}>
          {loading ? (
            <div style={{ display: 'flex', flexDirection: 'column', gap: SPACING.sm }}>
              <BarLoader />
              <SkeletonLoader rows={4} height={72} />
            </div>
          ) : error ? null : filteredEvents.length === 0 ? (
            <div
              style={{
                textAlign: 'center',
                padding: SPACING.xl,
                color: COLORS.text.tertiary,
                fontSize: FONT.size.sm,
              }}
            >
              No DLQ events in this view.
            </div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: SPACING.sm }}>
              {filteredEvents.map((ev) => {
                const succeeded = isSucceededStatus(ev.status);
                const failed = isFailedStatus(ev.status);
                const isBusy = busyId === ev.id;
                const isExpanded = expandedId === ev.id;

                return (
                  <div
                    key={ev.id}
                    onClick={() => setExpandedId(isExpanded ? null : ev.id)}
                    style={{
                      position: 'relative',
                      padding: SPACING.md,
                      borderRadius: RADIUS.md,
                      border: `1px solid ${COLORS.border.light}`,
                      backgroundColor: '#ffffff',
                      opacity: succeeded ? 0.75 : 1,
                      display: 'flex',
                      alignItems: 'flex-start',
                      gap: SPACING.sm,
                      cursor: 'pointer',
                    }}
                  >
                    {/* Status Icon */}
                    <div style={{ paddingTop: 2, flexShrink: 0 }}>
                      {succeeded ? (
                        <CheckCircle2 size={18} color="#16a34a" title="Replayed successfully" />
                      ) : failed ? (
                        <XCircle size={18} color="#dc2626" title="Replay failed" />
                      ) : (
                        <Clock size={18} color="#6b7280" title="Yet to replay" />
                      )}
                    </div>

                    {/* Event Details */}
                    <div style={{ flex: 1, minWidth: 0 }}>
                      <div style={{ display: 'flex', alignItems: 'center', gap: SPACING.xs, marginBottom: 4 }}>
                        <span
                          style={{
                            fontSize: FONT.size.xs,
                            fontWeight: 600,
                            color: COLORS.text.primary,
                          }}
                        >
                          {ev.errorType || 'UNKNOWN'}
                        </span>
                        {ev.targetTable && (
                          <span style={{ fontSize: FONT.size.xs, color: COLORS.text.tertiary }}>
                            • {ev.targetTable}
                          </span>
                        )}
                      </div>
                      <div
                        style={
                          isExpanded
                            ? {
                                fontSize: FONT.size.xs,
                                color: COLORS.text.secondary,
                                wordBreak: 'break-word',
                                marginBottom: 8,
                              }
                            : {
                                fontSize: FONT.size.xs,
                                color: COLORS.text.secondary,
                                whiteSpace: 'nowrap',
                                overflow: 'hidden',
                                textOverflow: 'ellipsis',
                              }
                        }
                      >
                        {ev.errorMessage || 'No error message'}
                      </div>
                      {isExpanded && (
                        <div
                          style={{
                            marginTop: 6,
                            paddingTop: 8,
                            borderTop: `1px solid ${COLORS.border.light}`,
                            display: 'flex',
                            flexDirection: 'column',
                            gap: 4,
                            fontSize: '11px',
                            color: COLORS.text.secondary,
                          }}
                        >
                          <div
                            style={{
                              display: 'grid',
                              gridTemplateColumns: 'repeat(2, minmax(0, 1fr))',
                              gap: '8px 12px',
                              padding: '10px 12px',
                              borderRadius: RADIUS.sm,
                              backgroundColor: COLORS.background?.secondary || '#f8fafc',
                              border: `1px solid ${COLORS.border.light}`,
                              marginBottom: 4,
                            }}
                          >
                            <div style={{ gridColumn: '1 / -1' }}>
                              <div style={{ fontSize: '10px', textTransform: 'uppercase', letterSpacing: '0.04em', color: COLORS.text.tertiary }}>
                                Event ID
                              </div>
                              <div style={{ fontFamily: 'monospace', fontSize: '11px', color: COLORS.text.primary, wordBreak: 'break-all' }}>
                                {ev.id}
                              </div>
                            </div>
                            <div>
                              <div style={{ fontSize: '10px', textTransform: 'uppercase', letterSpacing: '0.04em', color: COLORS.text.tertiary }}>
                                Status
                              </div>
                              <div style={{ fontWeight: 600, color: succeeded ? '#16a34a' : failed ? '#dc2626' : COLORS.text.primary }}>
                                {ev.status}
                              </div>
                            </div>
                            <div>
                              <div style={{ fontSize: '10px', textTransform: 'uppercase', letterSpacing: '0.04em', color: COLORS.text.tertiary }}>
                                Retry Count
                              </div>
                              <div style={{ fontWeight: 600, color: COLORS.text.primary }}>
                                {ev.retryCount ?? 0}
                              </div>
                            </div>
                            {ev.sourceTable && (
                              <div>
                                <div style={{ fontSize: '10px', textTransform: 'uppercase', letterSpacing: '0.04em', color: COLORS.text.tertiary }}>
                                  Source Table
                                </div>
                                <div style={{ color: COLORS.text.primary, wordBreak: 'break-word' }}>
                                  {ev.sourceTable}
                                </div>
                              </div>
                            )}
                            {ev.targetTable && (
                              <div>
                                <div style={{ fontSize: '10px', textTransform: 'uppercase', letterSpacing: '0.04em', color: COLORS.text.tertiary }}>
                                  Target Table
                                </div>
                                <div style={{ color: COLORS.text.primary, wordBreak: 'break-word' }}>
                                  {ev.targetTable}
                                </div>
                              </div>
                            )}
                            {ev.createdAt && (
                              <div>
                                <div style={{ fontSize: '10px', textTransform: 'uppercase', letterSpacing: '0.04em', color: COLORS.text.tertiary }}>
                                  Created
                                </div>
                                <div style={{ color: COLORS.text.secondary }}>
                                  {new Date(ev.createdAt).toLocaleString()}
                                </div>
                              </div>
                            )}
                            {ev.expiresAt && (
                              <div>
                                <div style={{ fontSize: '10px', textTransform: 'uppercase', letterSpacing: '0.04em', color: COLORS.text.tertiary }}>
                                  Expires
                                </div>
                                <div style={{ color: COLORS.text.secondary }}>
                                  {new Date(ev.expiresAt).toLocaleString()}
                                </div>
                              </div>
                            )}
                          </div>
                          {ev.payloadJson && showPayloadMap[ev.id] && (
                            <pre
                              style={{
                                margin: '4px 0 0',
                                padding: 8,
                                borderRadius: RADIUS.sm,
                                backgroundColor: COLORS.background?.secondary || '#f8fafc',
                                border: `1px solid ${COLORS.border.light}`,
                                fontSize: '11px',
                                overflowX: 'auto',
                                maxHeight: 160,
                              }}
                            >
                              {(() => {
                                try {
                                  return JSON.stringify(JSON.parse(ev.payloadJson), null, 2);
                                } catch {
                                  return ev.payloadJson;
                                }
                              })()}
                            </pre>
                          )}
                          {!succeeded && (
                            <div
                              style={{
                                display: 'flex',
                                justifyContent: 'flex-start',
                                gap: SPACING.xs,
                                marginTop: 8,
                              }}
                              onClick={(e) => e.stopPropagation()}
                            >
                              {ev.payloadJson && (
                                <Button
                                  variant="secondary"
                                  size="sm"
                                  onClick={() =>
                                    setShowPayloadMap((prev) => ({
                                      ...prev,
                                      [ev.id]: !prev[ev.id],
                                    }))
                                  }
                                >
                                  {showPayloadMap[ev.id] ? (
                                    <>
                                      <ChevronUp size={12} style={{ marginRight: 4 }} />
                                      Hide Event
                                    </>
                                  ) : (
                                    <>
                                      <ChevronDown size={12} style={{ marginRight: 4 }} />
                                      Show Event
                                    </>
                                  )}
                                </Button>
                              )}
                              {ev.errorId && (
                                <Button
                                  variant="secondary"
                                  size="sm"
                                  onClick={() => {
                                    navigate(`/pipelines/${pipelineId}/errors?errorId=${ev.errorId}`);
                                  }}
                                >
                                  <ExternalLink size={12} style={{ marginRight: 4 }} />
                                  View Error
                                </Button>
                              )}
                              <Button
                                variant="secondary"
                                size="sm"
                                disabled={isBusy}
                                onClick={() => handleReplayEvent(ev.id)}
                              >
                                <RefreshCw size={12} style={{ marginRight: 4 }} />
                                Replay
                              </Button>
                              <Button
                                variant="danger"
                                size="sm"
                                disabled={isBusy}
                                onClick={() => handleDeleteEvent(ev.id)}
                              >
                                <Trash2 size={12} style={{ marginRight: 4 }} />
                                Delete
                              </Button>
                            </div>
                          )}
                        </div>
                      )}
                    </div>

                    {/* Three-dot menu (hidden for succeeded or expanded events) */}
                    {!succeeded && !isExpanded && (
                      <div
                        style={{ position: 'relative', flexShrink: 0 }}
                        onClick={(e) => e.stopPropagation()}
                      >
                        <button
                          type="button"
                          disabled={isBusy}
                          onClick={() => setOpenMenuId(openMenuId === ev.id ? null : ev.id)}
                          aria-label="Event actions"
                          style={{
                            background: 'transparent',
                            border: 'none',
                            cursor: isBusy ? 'wait' : 'pointer',
                            padding: 4,
                            borderRadius: RADIUS.sm,
                            color: COLORS.text.secondary,
                            display: 'flex',
                            alignItems: 'center',
                          }}
                        >
                          <MoreVertical size={16} />
                        </button>

                        {openMenuId === ev.id && (
                          <div
                            style={{
                              position: 'absolute',
                              top: '100%',
                              right: 0,
                              marginTop: 4,
                              minWidth: 150,
                              backgroundColor: '#ffffff',
                              border: `1px solid ${COLORS.border.light}`,
                              borderRadius: RADIUS.sm,
                              boxShadow: '0 4px 12px rgba(15, 23, 42, 0.12)',
                              zIndex: 1010,
                              overflow: 'hidden',
                            }}
                          >
                            <button
                              type="button"
                              onClick={() => handleReplayEvent(ev.id)}
                              style={{
                                width: '100%',
                                padding: '8px 12px',
                                border: 'none',
                                background: 'transparent',
                                textAlign: 'left',
                                fontSize: FONT.size.xs,
                                color: COLORS.text.primary,
                                cursor: 'pointer',
                                display: 'flex',
                                alignItems: 'center',
                                gap: 8,
                              }}
                            >
                              <RefreshCw size={13} />
                              Replay Event
                            </button>
                            <button
                              type="button"
                              onClick={() => handleDeleteEvent(ev.id)}
                              style={{
                                width: '100%',
                                padding: '8px 12px',
                                border: 'none',
                                borderTop: `1px solid ${COLORS.border.light}`,
                                background: 'transparent',
                                textAlign: 'left',
                                fontSize: FONT.size.xs,
                                color: '#dc2626',
                                cursor: 'pointer',
                                display: 'flex',
                                alignItems: 'center',
                                gap: 8,
                              }}
                            >
                              <Trash2 size={13} />
                              Delete
                            </button>
                          </div>
                        )}
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          )}
        </div>

        {/* Pagination Footer */}
        {!loading && totalPages > 1 && (
          <div
            style={{
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              padding: `${SPACING.sm} ${SPACING.lg}`,
              borderTop: `1px solid ${COLORS.border.light}`,
              backgroundColor: COLORS.background?.secondary || '#f8fafc',
              fontSize: FONT.size.xs,
              color: COLORS.text.secondary,
            }}
          >
            <span>
              Page {page + 1} of {totalPages} ({totalElements} events)
            </span>
            <div style={{ display: 'flex', gap: SPACING.xs }}>
              <Button
                variant="secondary"
                size="sm"
                disabled={page === 0}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
              >
                Previous
              </Button>
              <Button
                variant="secondary"
                size="sm"
                disabled={page + 1 >= totalPages}
                onClick={() => setPage((p) => p + 1)}
              >
                Next
              </Button>
            </div>
          </div>
        )}
      </div>

      {/* Replay All Confirmation */}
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
