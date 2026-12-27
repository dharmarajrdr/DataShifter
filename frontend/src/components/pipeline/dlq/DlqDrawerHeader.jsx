import { Info, RefreshCw, X } from 'lucide-react';
import { useState } from 'react';
import { COLORS, FONT, BORDER_RADIUS as RADIUS, SPACING } from '../../../constants/design';
import { Button } from '../../common';
import { TABS } from './dlqUtils';

export const DlqDrawerHeader = ({
  totalElements,
  replayableCount,
  replayingAll,
  loading,
  activeTab,
  counts,
  onTabChange,
  onReplayAllClick,
  onClose,
}) => {
  const [showInfo, setShowInfo] = useState(false);

  return (
    <>
      <div
        style={{
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          padding: `${SPACING.md} ${SPACING.lg}`,
          borderBottom: `1px solid ${COLORS.border.light}`,
        }}
      >
        <div style={{ position: 'relative' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
            <h3 style={{ margin: 0, fontSize: FONT.size.lg, fontWeight: 600, color: COLORS.text.primary }}>
              Dead Letter Queue (DLQ)
            </h3>
            <button
              type="button"
              onClick={() => setShowInfo((prev) => !prev)}
              onMouseEnter={() => setShowInfo(true)}
              onMouseLeave={() => setShowInfo(false)}
              aria-label="DLQ info"
              style={{
                background: 'transparent',
                border: 'none',
                cursor: 'pointer',
                padding: 2,
                color: COLORS.text.tertiary,
                display: 'flex',
                alignItems: 'center',
              }}
            >
              <Info size={15} />
            </button>
          </div>
          {showInfo && (
            <div
              style={{
                position: 'absolute',
                top: '100%',
                left: 0,
                marginTop: 6,
                width: 280,
                padding: '8px 10px',
                borderRadius: RADIUS.sm,
                backgroundColor: '#0f172a',
                color: '#ffffff',
                fontSize: FONT.size.xs,
                lineHeight: 1.4,
                boxShadow: '0 4px 12px rgba(15, 23, 42, 0.2)',
                zIndex: 1020,
              }}
            >
              Undeploying this pipeline will permanently clear all queued DLQ events.
            </div>
          )}
          <span style={{ fontSize: FONT.size.xs, color: COLORS.text.tertiary, lineHeight: '25px' }}>
            {!loading && `${totalElements} event${totalElements !== 1 ? 's' : ''}`}
          </span>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: SPACING.xs }}>
          <Button
            variant="primary"
            size="s"
            disabled={replayableCount === 0 || replayingAll || loading}
            onClick={onReplayAllClick}
          >
            <RefreshCw size={13} style={{ marginRight: 4 }} />
            {replayingAll ? 'Replaying...' : `Replay All (${replayableCount})`}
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

      {!loading && (
        <div
          style={{
            display: 'flex',
            gap: SPACING.xs,
            padding: `${SPACING.sm} ${SPACING.lg}`,
            borderBottom: `1px solid ${COLORS.border.light}`,
            backgroundColor: COLORS.background?.secondary || '#f8fafc',
          }}
        >
          {TABS.map((tab) => {
            const isActive = activeTab === tab.key;
            return (
              <button
                key={tab.key}
                type="button"
                onClick={() => onTabChange(tab.key)}
                style={{
                  padding: '6px 12px',
                  fontSize: FONT.size.xs,
                  fontWeight: isActive ? 600 : 500,
                  borderRadius: RADIUS.sm,
                  border: `1px solid ${isActive ? COLORS.brand.primary : COLORS.border.light}`,
                  backgroundColor: isActive ? COLORS.brand.primary : '#ffffff',
                  color: isActive ? '#ffffff' : COLORS.text.secondary,
                  cursor: 'pointer',
                }}
              >
                {tab.label} ({counts[tab.key]})
              </button>
            );
          })}
        </div>
      )}
    </>
  );
};

export default DlqDrawerHeader;
