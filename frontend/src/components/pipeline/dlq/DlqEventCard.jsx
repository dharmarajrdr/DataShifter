import {
  Check,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Clock,
  Copy,
  ExternalLink,
  MoreVertical,
  RefreshCw,
  Trash2,
  XCircle,
} from 'lucide-react';
import { COLORS, FONT, BORDER_RADIUS as RADIUS, SPACING } from '../../../constants/design';
import { Button } from '../../common';
import { formatJsonString, isFailedStatus, isSucceededStatus, renderHighlightedJson } from './dlqUtils';

export const DlqEventCard = ({
  ev,
  isExpanded,
  isMenuOpen,
  isBusy,
  showPayload,
  isCopied,
  onToggleExpand,
  onToggleMenu,
  onTogglePayload,
  onCopyPayload,
  onViewError,
  onReplay,
  onDelete,
}) => {
  const succeeded = isSucceededStatus(ev.status);
  const failed = isFailedStatus(ev.status);

  return (
    <div
      onClick={onToggleExpand}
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
      <div style={{ paddingTop: 2, flexShrink: 0 }}>
        {succeeded ? (
          <CheckCircle2 size={18} color="#16a34a" title="Replayed successfully" />
        ) : failed ? (
          <XCircle size={18} color="#dc2626" title="Replay failed" />
        ) : (
          <Clock size={18} color="#6b7280" title="Yet to replay" />
        )}
      </div>

      <div style={{ flex: 1, minWidth: 0 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: SPACING.xs, marginBottom: 4 }}>
          <span style={{ fontSize: FONT.size.xs, fontWeight: 600, color: COLORS.text.primary }}>
            {ev.errorType || 'UNKNOWN'}
          </span>
          {ev.targetTable && (
            <span style={{ fontSize: FONT.size.xs, color: COLORS.text.tertiary }}>• {ev.targetTable}</span>
          )}
        </div>

        <div
          style={
            isExpanded
              ? { fontSize: FONT.size.xs, color: COLORS.text.secondary, wordBreak: 'break-word', marginBottom: 8 }
              : { fontSize: FONT.size.xs, color: COLORS.text.secondary, whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }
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
                <div style={{ fontSize: '10px', textTransform: 'uppercase', letterSpacing: '0.04em', color: COLORS.text.tertiary }}>Event ID</div>
                <div style={{ fontFamily: 'monospace', fontSize: '11px', color: COLORS.text.primary, wordBreak: 'break-all' }}>{ev.id}</div>
              </div>
              <div>
                <div style={{ fontSize: '10px', textTransform: 'uppercase', letterSpacing: '0.04em', color: COLORS.text.tertiary }}>Status</div>
                <div style={{ fontWeight: 600, color: succeeded ? '#16a34a' : failed ? '#dc2626' : COLORS.text.primary }}>{ev.status}</div>
              </div>
              <div>
                <div style={{ fontSize: '10px', textTransform: 'uppercase', letterSpacing: '0.04em', color: COLORS.text.tertiary }}>Retry Count</div>
                <div style={{ fontWeight: 600, color: COLORS.text.primary }}>{ev.retryCount ?? 0}</div>
              </div>
              {ev.sourceTable && (
                <div>
                  <div style={{ fontSize: '10px', textTransform: 'uppercase', letterSpacing: '0.04em', color: COLORS.text.tertiary }}>Source Table</div>
                  <div style={{ color: COLORS.text.primary, wordBreak: 'break-word' }}>{ev.sourceTable}</div>
                </div>
              )}
              {ev.targetTable && (
                <div>
                  <div style={{ fontSize: '10px', textTransform: 'uppercase', letterSpacing: '0.04em', color: COLORS.text.tertiary }}>Target Table</div>
                  <div style={{ color: COLORS.text.primary, wordBreak: 'break-word' }}>{ev.targetTable}</div>
                </div>
              )}
              {ev.createdAt && (
                <div>
                  <div style={{ fontSize: '10px', textTransform: 'uppercase', letterSpacing: '0.04em', color: COLORS.text.tertiary }}>Created</div>
                  <div style={{ color: COLORS.text.secondary }}>{new Date(ev.createdAt).toLocaleString()}</div>
                </div>
              )}
              {ev.expiresAt && (
                <div>
                  <div style={{ fontSize: '10px', textTransform: 'uppercase', letterSpacing: '0.04em', color: COLORS.text.tertiary }}>Expires</div>
                  <div style={{ color: COLORS.text.secondary }}>{new Date(ev.expiresAt).toLocaleString()}</div>
                </div>
              )}
            </div>

            {ev.payloadJson && showPayload && (
              <div style={{ position: 'relative', margin: '4px 0 0' }} onClick={(e) => e.stopPropagation()}>
                <button
                  type="button"
                  title={isCopied ? 'Copied!' : 'Copy JSON'}
                  onClick={() => onCopyPayload(formatJsonString(ev.payloadJson))}
                  style={{
                    position: 'absolute',
                    top: 6,
                    right: 6,
                    background: '#ffffff',
                    border: `1px solid ${COLORS.border.light}`,
                    borderRadius: RADIUS.sm,
                    padding: 4,
                    cursor: 'pointer',
                    color: isCopied ? '#16a34a' : COLORS.text.secondary,
                    display: 'flex',
                    alignItems: 'center',
                  }}
                >
                  {isCopied ? <Check size={12} /> : <Copy size={12} />}
                </button>
                <pre
                  style={{
                    margin: 0,
                    padding: '8px 32px 8px 8px',
                    borderRadius: RADIUS.sm,
                    backgroundColor: COLORS.background?.secondary || '#f8fafc',
                    border: `1px solid ${COLORS.border.light}`,
                    fontSize: '11px',
                    fontFamily: 'ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace',
                    lineHeight: 1.5,
                    overflowX: 'auto',
                    maxHeight: 160,
                  }}
                >
                  {renderHighlightedJson(ev.payloadJson)}
                </pre>
              </div>
            )}

            {!succeeded && (
              <div style={{ display: 'flex', justifyContent: 'flex-start', gap: SPACING.xs, marginTop: 8 }} onClick={(e) => e.stopPropagation()}>
                {ev.payloadJson && (
                  <Button variant="secondary" size="sm" onClick={onTogglePayload}>
                    {showPayload ? <><ChevronUp size={12} style={{ marginRight: 4 }} />Hide Event</> : <><ChevronDown size={12} style={{ marginRight: 4 }} />Show Event</>}
                  </Button>
                )}
                {ev.errorId && (
                  <Button variant="secondary" size="sm" onClick={onViewError}>
                    <ExternalLink size={12} style={{ marginRight: 4 }} />View Error
                  </Button>
                )}
                <Button variant="secondary" size="sm" disabled={isBusy} onClick={onReplay}>
                  <RefreshCw size={12} style={{ marginRight: 4 }} />Replay
                </Button>
                <Button variant="danger" size="sm" disabled={isBusy} onClick={onDelete}>
                  <Trash2 size={12} style={{ marginRight: 4 }} />Delete
                </Button>
              </div>
            )}
          </div>
        )}
      </div>

      {!succeeded && !isExpanded && (
        <div style={{ position: 'relative', flexShrink: 0 }} onClick={(e) => e.stopPropagation()}>
          <button
            type="button"
            disabled={isBusy}
            onClick={onToggleMenu}
            aria-label="Event actions"
            style={{ background: 'transparent', border: 'none', cursor: isBusy ? 'wait' : 'pointer', padding: 4, borderRadius: RADIUS.sm, color: COLORS.text.secondary, display: 'flex', alignItems: 'center' }}
          >
            <MoreVertical size={16} />
          </button>

          {isMenuOpen && (
            <div style={{ position: 'absolute', top: '100%', right: 0, marginTop: 4, minWidth: 150, backgroundColor: '#ffffff', border: `1px solid ${COLORS.border.light}`, borderRadius: RADIUS.sm, boxShadow: '0 4px 12px rgba(15, 23, 42, 0.12)', zIndex: 1010, overflow: 'hidden' }}>
              <button type="button" onClick={onReplay} style={{ width: '100%', padding: '8px 12px', border: 'none', background: 'transparent', textAlign: 'left', fontSize: FONT.size.xs, color: COLORS.text.primary, cursor: 'pointer', display: 'flex', alignItems: 'center', gap: 8 }}>
                <RefreshCw size={13} />Replay Event
              </button>
              <button type="button" onClick={onDelete} style={{ width: '100%', padding: '8px 12px', border: 'none', borderTop: `1px solid ${COLORS.border.light}`, background: 'transparent', textAlign: 'left', fontSize: FONT.size.xs, color: '#dc2626', cursor: 'pointer', display: 'flex', alignItems: 'center', gap: 8 }}>
                <Trash2 size={13} />Delete
              </button>
            </div>
          )}
        </div>
      )}
    </div>
  );
};

export default DlqEventCard;
