import { useState, useRef, useEffect, useLayoutEffect } from 'react';
import { BarLoader, SkeletonLoader } from '../common';
import BeetelPlanCard from './BeetelPlanCard';
import BeetelCanvasHeader from './BeetelCanvasHeader';
import BeetelMarkdownRenderer from './BeetelMarkdownRenderer';
import { formatAiError } from '../../utils/aiErrorFormatter';
import {
  ALLOWED_ATTACHMENT_EXTENSIONS,
  validateAttachment,
  formatAttachmentsForPrompt,
  parseUserMessageAttachments,
} from '../../config/beetelAttachments';

const renderAuditText = (t) => String(t || '').split(/(\*\*.*?\*\*)/g).map((p, i) => (p.startsWith('**') && p.endsWith('**') ? <strong key={i} className="font-semibold text-slate-800">{p.slice(2, -2)}</strong> : p));

export const BeetelChatCanvas = ({
  session, messages = [], loading = false, sending = false, userInitials = 'DR',
  hasMore = false, loadingOlder = false, onLoadOlder, onShareClick, onConfirmPlan, onRejectPlan, onSendMessage, onAttachmentError, aiError = null, onDismissError,
}) => {
  const [inputText, setInputText] = useState('');
  const [attachments, setAttachments] = useState([]);
  const fileInputRef = useRef(null);
  const endRef = useRef(null), listRef = useRef(null), scrollSnapshotRef = useRef(null), isPrependRef = useRef(false);

  useEffect(() => {
    if (isPrependRef.current) { isPrependRef.current = false; return; }
    const scroll = () => { if (listRef.current) listRef.current.scrollTop = listRef.current.scrollHeight; };
    scroll(); const t = setTimeout(scroll, 50); return () => clearTimeout(t);
  }, [messages, sending]);

  useLayoutEffect(() => {
    if (scrollSnapshotRef.current && listRef.current) {
      listRef.current.scrollTop = listRef.current.scrollHeight - scrollSnapshotRef.current.prevHeight + scrollSnapshotRef.current.prevTop;
      scrollSnapshotRef.current = null;
    }
  }, [messages]);

  const handleScroll = (e) => {
    if (e.currentTarget.scrollTop <= 40 && hasMore && !loadingOlder && onLoadOlder) {
      scrollSnapshotRef.current = { prevHeight: e.currentTarget.scrollHeight, prevTop: e.currentTarget.scrollTop };
      isPrependRef.current = true; onLoadOlder();
    }
  };

  const handleFileChange = async (e) => {
    const files = Array.from(e.target.files || []);
    e.target.value = '';
    if (!files.length) return;
    const next = [...attachments];
    for (const file of files) {
      const err = validateAttachment(file, next.length);
      if (err) {
        if (onAttachmentError) onAttachmentError(err);
        continue;
      }
      const content = await file.text();
      next.push({ name: file.name, size: file.size, content });
    }
    setAttachments(next);
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    const trimmed = inputText.trim();
    if ((!trimmed && attachments.length === 0) || sending) return;
    const attachmentBlock = formatAttachmentsForPrompt(attachments);
    const fullMessage = [trimmed, attachmentBlock].filter(Boolean).join('\n\n');
    onSendMessage(fullMessage);
    setInputText('');
    setAttachments([]);
  };

  return (
    <div className="card bg-white border border-slate-200 rounded-xl overflow-hidden flex flex-col h-full shadow-xs">
      <BeetelCanvasHeader session={session} onShareClick={onShareClick} />
      <div ref={listRef} onScroll={handleScroll} className="flex-1 min-h-0 p-5 overflow-y-auto flex flex-col gap-4">
        {loadingOlder && (<div id="beetel-loading-older" className="flex items-center justify-center gap-2 py-1 text-[11px] text-slate-400 shrink-0"><i className="fa-solid fa-circle-notch fa-spin text-indigo-500" /><span>Loading older messages...</span></div>)}
        {loading ? (
          <div>
            <BarLoader />
            <div className="w-full grid grid-cols-1 md:grid-cols-2 gap-4 mt-6">
              <SkeletonLoader variant="card" count={4} />
            </div>
          </div>
        ) : messages.length === 0 ? (
          <div className="flex flex-col items-center justify-center h-full text-center p-6 text-slate-400">
            <div className="w-12 h-12 rounded-xl bg-indigo-50 text-indigo-600 border border-indigo-100 flex items-center justify-center text-xl mb-3"><i className="fa-solid fa-robot" /></div>
            <p className="text-sm font-semibold text-slate-700 mb-1">Beetel Agent is ready</p>
            <p className="text-xs text-slate-500 max-w-sm">Ask Beetel to synthesize continuous pipelines, diagnose schema bottlenecks, or generate custom UDF bytecode.</p>
          </div>
        ) : (
          messages.map((m, idx) => {
            if (m.role === 'AUDIT' || m.role === 'SYSTEM' || /granted access to/i.test(m.content || '')) {
              return (
                <div key={m.id || idx} className="beetel-audit-message w-full flex justify-center my-1 select-none">
                  <div className="inline-flex items-center gap-1.5 px-3.5 py-1 rounded-lg bg-slate-100 border border-slate-200/80 text-[11px] text-slate-600 shadow-2xs text-center max-w-md">
                    <i className="fa-solid fa-user-check text-[10px] text-emerald-600" />
                    <span>{renderAuditText(m.content)}</span>
                  </div>
                </div>
              );
            }
            if (m.role === 'ERROR') {
              const err = formatAiError(m.content);
              return (
                <div key={m.id || idx} className="w-full max-w-[85%] mr-auto px-3.5 py-2.5 rounded-xl bg-rose-50 border border-rose-200 text-rose-900 flex items-start gap-2.5 text-xs shadow-2xs">
                  <i className="fa-solid fa-circle-exclamation text-rose-500 mt-0.5 shrink-0" />
                  <div className="flex-1 min-w-0">
                    <div className="font-semibold text-rose-800">{err.title}</div>
                    <div className="text-rose-700 mt-0.5 leading-relaxed break-words">{err.message}</div>
                  </div>
                </div>
              );
            }
            const isUser = m.role === 'USER';
            const parsedUserMsg = isUser ? parseUserMessageAttachments(m.content) : null;
            const displayContent = isUser ? parsedUserMsg.text : m.content;
            const attachedFiles = isUser ? parsedUserMsg.attachedFiles : [];
            return (
              <div key={m.id || idx} className={`flex items-start gap-2.5 max-w-[85%] min-w-0 ${isUser ? 'ml-auto flex-row-reverse text-right' : 'mr-auto flex-row text-left'}`}>
                <div className={`w-8 h-8 rounded-full flex items-center justify-center font-bold text-xs shrink-0 select-none ${isUser ? 'bg-slate-300 text-slate-800' : 'bg-indigo-600 text-white'}`}>{isUser ? (m.senderInitials || userInitials) : <i className="fa-solid fa-robot text-xs" />}</div>
                <div className={`min-w-0 max-w-full rounded-2xl p-3.5 text-xs leading-relaxed text-left ${isUser ? 'bg-indigo-50/80 border border-indigo-200 text-indigo-950 rounded-tr-xs' : 'bg-white border border-slate-200 text-slate-800 rounded-tl-xs shadow-xs'}`}>
                  {displayContent && <BeetelMarkdownRenderer content={displayContent} isUser={isUser} />}
                  {attachedFiles.length > 0 && (
                    <div className={`flex flex-wrap gap-1.5 ${displayContent ? 'mt-2 pt-2 border-t border-indigo-200/70' : ''}`}>
                      {attachedFiles.map((fileName, fIdx) => (
                        <span key={`${fileName}-${fIdx}`} className="inline-flex items-center gap-1.5 px-2 py-0.5 rounded-md text-[11px] font-medium bg-white/90 text-indigo-700 border border-indigo-200">
                          <i className="fa-solid fa-file-code text-[10px]" />
                          <span>{fileName}</span>
                        </span>
                      ))}
                    </div>
                  )}
                  {m.plan && <BeetelPlanCard plan={m.plan} onConfirm={onConfirmPlan} onReject={onRejectPlan} />}
                </div>
              </div>
            );
          })
        )}
        {sending && (
          <div className="flex items-start gap-2.5 mr-auto max-w-[85%]">
            <div className="w-8 h-8 rounded-full bg-indigo-600 text-white flex items-center justify-center shrink-0"><i className="fa-solid fa-robot text-xs" /></div>
            <div className="bg-white border border-slate-200 rounded-2xl rounded-tl-xs p-3 text-xs text-slate-500 italic flex items-center gap-2"><i className="fa-solid fa-circle-notch fa-spin text-indigo-600" /><span>Beetel is analyzing catalog and synthesizing...</span></div>
          </div>
        )}
        <div ref={endRef} />
      </div>
      {aiError && (
        <div className="mx-3.5 mt-2 mb-1 px-3.5 py-2.5 rounded-lg bg-rose-50 border border-rose-200 text-rose-900 flex items-start gap-2.5 text-xs shrink-0">
          <i className="fa-solid fa-circle-exclamation text-rose-500 mt-0.5 shrink-0" />
          <div className="flex-1 min-w-0">
            <div className="font-semibold text-rose-800">{aiError.title}</div>
            <div className="text-rose-700 mt-0.5 leading-relaxed break-words">{aiError.message}</div>
          </div>
          {onDismissError && (
            <button type="button" onClick={onDismissError} className="text-rose-400 hover:text-rose-700 shrink-0" title="Dismiss">
              <i className="fa-solid fa-xmark" />
            </button>
          )}
        </div>
      )}
      {attachments.length > 0 && (
        <div className="px-3.5 pt-2.5 pb-1 border-t border-slate-100 bg-slate-50/70 flex flex-wrap gap-1.5">
          {attachments.map((att, idx) => (
            <span key={`${att.name}-${idx}`} className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-md text-[11px] font-medium bg-indigo-50 text-indigo-700 border border-indigo-200">
              <i className="fa-solid fa-file-code text-[10px]" />
              <span className="max-w-[180px] truncate">{att.name}</span>
              <button type="button" onClick={() => setAttachments((p) => p.filter((_, i) => i !== idx))} className="text-indigo-400 hover:text-indigo-700 ml-0.5" title="Remove attachment">
                <i className="fa-solid fa-xmark text-[10px]" />
              </button>
            </span>
          ))}
        </div>
      )}
      <form onSubmit={handleSubmit} className="p-3.5 border-t border-slate-200 bg-white flex gap-2.5 items-center">
        <input ref={fileInputRef} type="file" multiple accept={ALLOWED_ATTACHMENT_EXTENSIONS.join(',')} onChange={handleFileChange} className="hidden" />
        <button type="button" onClick={() => fileInputRef.current?.click()} disabled={sending} title={`Attach files (${ALLOWED_ATTACHMENT_EXTENSIONS.join(', ')})`} className="px-2.5 py-2.5 rounded-lg border border-slate-300 bg-white hover:bg-slate-50 text-slate-600 hover:text-indigo-600 disabled:opacity-50 text-xs transition-colors shrink-0">
          <i className="fa-solid fa-paperclip" />
        </button>
        <input type="text" value={inputText} onChange={(e) => setInputText(e.target.value)} placeholder="Ask Beetel Agent to synthesize, debug, or validate pipelines..." className="flex-1 text-xs px-3.5 py-2.5 rounded-lg border border-slate-300 bg-white focus:outline-none focus:border-indigo-600" readOnly={sending} />
        <button type="submit" disabled={sending || (!inputText.trim() && attachments.length === 0)} className="px-4 py-2 bg-indigo-600 hover:bg-indigo-700 disabled:opacity-50 text-white font-semibold text-xs rounded-lg flex items-center gap-1.5 shrink-0 transition-colors shadow-xs">
          <span>Send</span><i className="fa-solid fa-paper-plane text-[10px]" />
        </button>
      </form>
    </div>
  );
};

export default BeetelChatCanvas;
