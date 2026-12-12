import React, { useEffect, useState } from 'react';
import { COLORS } from '../../constants/design';
import { aiApi } from '../../services/api';
import BeetelChatWorkspace from './BeetelChatWorkspace';
import BeetelDrawerHeader from './BeetelDrawerHeader';

export const BeetelDrawerPanel = ({
  isOpen,
  onClose,
  width,
  isResizing,
  onResizeStart,
  routeContext,
  sessionId,
  setSessionId,
  minWidth = 380,
}) => {
  const [showHistory, setShowHistory] = useState(false);
  const [sessions, setSessions] = useState([]);
  const [loadingHistory, setLoadingHistory] = useState(false);

  useEffect(() => {
    if (!showHistory) return;
    let cancelled = false;
    setLoadingHistory(true);
    aiApi.listSessions()
      .then((res) => {
        if (!cancelled) setSessions(res?.data || []);
      })
      .catch(() => {
        if (!cancelled) setSessions([]);
      })
      .finally(() => {
        if (!cancelled) setLoadingHistory(false);
      });
    return () => { cancelled = true; };
  }, [showHistory]);

  return (
    <>
      <div
        id="beetel-drawer-backdrop"
        onClick={() => !isResizing && onClose()}
        style={{
          position: 'fixed',
          inset: 0,
          background: 'rgba(15, 23, 42, 0.25)',
          zIndex: 1040,
          backdropFilter: 'blur(2px)',
          opacity: isOpen ? 1 : 0,
          pointerEvents: isOpen ? 'auto' : 'none',
          transition: 'opacity 0.3s ease',
        }}
      />
      <div
        id="beetel-drawer-container"
        style={{
          width: `${width}px`,
          maxWidth: 'calc(100vw - 40px)',
          minWidth: `${minWidth}px`,
          height: '100vh',
          position: 'fixed',
          top: 0,
          right: 0,
          background: COLORS.background.primary,
          display: 'flex',
          flexDirection: 'column',
          zIndex: 1050,
          boxShadow: '-8px 0 32px rgba(0, 0, 0, 0.18)',
          userSelect: isResizing ? 'none' : 'auto',
          transform: isOpen ? 'translateX(0)' : 'translateX(100%)',
          pointerEvents: isOpen ? 'auto' : 'none',
          transition: isResizing ? 'none' : 'transform 0.3s cubic-bezier(0.16, 1, 0.3, 1)',
        }}
      >
        <div
          onMouseDown={onResizeStart}
          title="Drag to resize Beetel panel"
          style={{
            position: 'absolute',
            top: 0,
            bottom: 0,
            left: -5,
            width: 10,
            cursor: 'col-resize',
            zIndex: 1060,
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
          }}
        >
          <div
            style={{
              width: 3,
              height: 36,
              borderRadius: 2,
              background: isResizing ? COLORS.brand.primary : COLORS.border.medium,
              opacity: isResizing ? 1 : 0.6,
              transition: 'background 0.15s, opacity 0.15s',
            }}
          />
        </div>

        <BeetelDrawerHeader
          routeContext={routeContext}
          onClose={onClose}
          showHistory={showHistory}
          onToggleHistory={() => setShowHistory((p) => !p)}
        />

        <div style={{ flex: 1, minHeight: 0, overflow: showHistory ? 'auto' : 'hidden' }}>
          {showHistory ? (
            <div className="p-3 space-y-2">
              {loadingHistory ? (
                <div className="text-xs text-slate-400 py-8 text-center">Loading conversations...</div>
              ) : sessions.length === 0 ? (
                <div className="text-xs text-slate-400 py-8 text-center">No previous conversations found.</div>
              ) : (
                sessions.map((s) => (
                  <button
                    key={s.id}
                    type="button"
                    onClick={() => {
                      setSessionId(s.id);
                      setShowHistory(false);
                    }}
                    className={`w-full text-left p-3 rounded-lg border transition-colors duration-150 ${
                      s.id === sessionId
                        ? 'bg-indigo-50 border-indigo-200'
                        : 'bg-white border-slate-200 hover:bg-slate-50'
                    }`}
                  >
                    <div className="text-xs font-semibold text-slate-900 truncate">
                      {s.title || 'Untitled conversation'}
                    </div>
                    <div className="mt-1 flex items-center justify-between text-[11px] text-slate-500">
                      <span>{s.contextType && s.contextType !== 'NONE' ? s.contextType : 'General'}</span>
                      <span>{s.updatedAt || s.createdAt ? new Date(s.updatedAt || s.createdAt).toLocaleDateString() : ''}</span>
                    </div>
                  </button>
                ))
              )}
            </div>
          ) : (
            <BeetelChatWorkspace
              sessionId={sessionId}
              onSessionCreated={(s) => setSessionId(s?.id || null)}
              initialContextType={routeContext?.type}
              initialContextEntityId={routeContext?.id}
              compact={true}
            />
          )}
        </div>
      </div>
    </>
  );
};

export default BeetelDrawerPanel;
