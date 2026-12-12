import React, { useEffect, useId, useState } from 'react';

export const MermaidCodeBlock = ({ code }) => {
  const [view, setView] = useState('preview');
  const [svg, setSvg] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [copied, setCopied] = useState(false);
  const rawId = useId();
  const baseId = `mermaid-${rawId.replace(/[^a-zA-Z0-9_-]/g, '')}`;

  useEffect(() => {
    if (view !== 'preview' || !code) return;
    let cancelled = false;
    setLoading(true);
    setError('');
    const renderId = `${baseId}-${Date.now()}`;
    import('mermaid')
      .then((mod) => {
        const mermaid = mod.default || mod;
        mermaid.initialize({ startOnLoad: false, theme: 'default', securityLevel: 'loose' });
        return mermaid.render(renderId, code.trim());
      })
      .then(({ svg: rendered }) => {
        if (!cancelled) {
          setSvg(rendered);
          setLoading(false);
        }
      })
      .catch((err) => {
        if (!cancelled) {
          setError(err?.message || 'Failed to render Mermaid diagram');
          setLoading(false);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [code, baseId, view]);

  const handleCopy = () => {
    navigator.clipboard?.writeText(code);
    setCopied(true);
    setTimeout(() => setCopied(false), 1500);
  };

  return (
    <div className="my-2.5 rounded-lg border border-slate-200 bg-white overflow-hidden">
      <div className="flex items-center justify-between px-3 py-1.5 bg-slate-50 border-b border-slate-200 text-xs">
        <span className="font-mono font-semibold text-slate-600">mermaid</span>
        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={() => setView('preview')}
            className={`px-2 py-0.5 rounded font-medium transition-colors duration-150 ${
              view === 'preview'
                ? 'bg-indigo-600 text-white'
                : 'text-slate-600 hover:bg-slate-200/70'
            }`}
          >
            Preview
          </button>
          <button
            type="button"
            onClick={() => setView('code')}
            className={`px-2 py-0.5 rounded font-medium transition-colors duration-150 ${
              view === 'code'
                ? 'bg-indigo-600 text-white'
                : 'text-slate-600 hover:bg-slate-200/70'
            }`}
          >
            Code
          </button>
          <button
            type="button"
            onClick={handleCopy}
            className="px-2 py-0.5 rounded font-medium text-slate-600 hover:bg-slate-200/70 transition-colors duration-150"
          >
            {copied ? 'Copied' : 'Copy'}
          </button>
        </div>
      </div>

      {view === 'preview' ? (
        <div className="p-4 overflow-x-auto bg-white min-h-[120px] flex items-center justify-center">
          {loading ? (
            <div className="flex items-center gap-2 text-xs text-slate-500">
              <svg className="w-4 h-4 animate-spin text-indigo-600" viewBox="0 0 24 24" fill="none">
                <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="3" />
                <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8v3a5 5 0 00-5 5H4z" />
              </svg>
              <span>Rendering diagram...</span>
            </div>
          ) : error ? (
            <div className="text-xs text-rose-600 font-mono whitespace-pre-wrap">{error}</div>
          ) : (
            <div className="w-full flex justify-center" dangerouslySetInnerHTML={{ __html: svg }} />
          )}
        </div>
      ) : (
        <pre className="p-3 overflow-x-auto bg-slate-900 text-slate-100 text-xs font-mono leading-relaxed m-0">
          <code>{code}</code>
        </pre>
      )}
    </div>
  );
};

export default MermaidCodeBlock;
