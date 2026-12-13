import React, { useEffect, useMemo, useRef, useState } from 'react';

/**
 * Reusable searchable single-select dropdown matching DataShifter's AdapterSelectDropdown style.
 */
export const SearchableSelect = ({
  id = 'searchable-select',
  options = [],
  value = '',
  onChange,
  placeholder = 'Select an option...',
  searchPlaceholder = 'Search...',
  emptyText = 'No matching options found',
  disabled = false,
  hasError = false,
}) => {
  const [open, setOpen] = useState(false);
  const [search, setSearch] = useState('');
  const dropRef = useRef(null);

  const normalized = useMemo(
    () =>
      options.map((opt) =>
        typeof opt === 'string'
          ? { value: opt, label: opt }
          : { value: opt.value ?? opt.id, label: opt.label ?? opt.name ?? String(opt.value ?? opt.id), sublabel: opt.sublabel }
      ),
    [options]
  );

  const selected = normalized.find((o) => o.value === value);

  useEffect(() => {
    const handler = (e) => {
      if (dropRef.current && !dropRef.current.contains(e.target)) setOpen(false);
    };
    document.addEventListener('mousedown', handler);
    return () => document.removeEventListener('mousedown', handler);
  }, []);

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase();
    if (!q) return normalized;
    return normalized.filter(
      (o) =>
        o.label.toLowerCase().includes(q) ||
        (o.sublabel && o.sublabel.toLowerCase().includes(q))
    );
  }, [normalized, search]);

  return (
    <div id={id} ref={dropRef} className="relative w-full">
      <button
        type="button"
        disabled={disabled}
        onClick={() => !disabled && setOpen((o) => !o)}
        className={`w-full px-3 py-2 rounded-lg border bg-white text-xs text-left flex items-center justify-between gap-2 transition focus:outline-none ${
          disabled
            ? 'bg-slate-50 text-slate-400 border-slate-200 cursor-not-allowed'
            : hasError
            ? 'border-rose-400 hover:border-rose-500'
            : 'border-slate-300 hover:border-indigo-400 focus:border-indigo-600'
        }`}
      >
        <span className={`truncate ${selected ? 'text-slate-900 font-medium' : 'text-slate-400'}`}>
          {selected ? selected.label : placeholder}
        </span>
        <i className={`fa-solid fa-chevron-down text-[10px] text-slate-400 shrink-0 transition-transform ${open ? 'rotate-180' : ''}`} />
      </button>

      {open && (
        <div className="absolute left-0 right-0 mt-1.5 bg-white border border-slate-200 rounded-xl shadow-lg z-50 overflow-hidden">
          <div className="p-2 border-b border-slate-100 bg-slate-50/70">
            <div className="relative">
              <i className="fa-solid fa-magnifying-glass text-[10px] text-slate-400 absolute left-2.5 top-1/2 -translate-y-1/2" />
              <input
                type="text"
                autoFocus
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder={searchPlaceholder}
                className="w-full pl-7 pr-2.5 py-1.5 text-xs bg-white border border-slate-200 rounded-lg focus:outline-none focus:border-indigo-500"
              />
            </div>
          </div>
          <div className="max-h-56 overflow-y-auto divide-y divide-slate-100">
            {filtered.length === 0 ? (
              <div className="p-3 text-center text-xs text-slate-400 italic">{emptyText}</div>
            ) : (
              filtered.map((opt) => {
                const isSelected = opt.value === value;
                return (
                  <button
                    key={opt.value}
                    type="button"
                    onClick={() => {
                      onChange(opt.value);
                      setOpen(false);
                      setSearch('');
                    }}
                    className={`w-full px-3 py-2 text-left flex items-center justify-between gap-2 text-xs transition hover:bg-indigo-50/70 ${
                      isSelected ? 'bg-indigo-50/50 text-indigo-700 font-semibold' : 'text-slate-700'
                    }`}
                  >
                    <div className="min-w-0">
                      <div className="truncate">{opt.label}</div>
                      {opt.sublabel && <div className="text-[10px] text-slate-400 truncate">{opt.sublabel}</div>}
                    </div>
                    {isSelected && <i className="fa-solid fa-check text-indigo-600 text-[10px] shrink-0" />}
                  </button>
                );
              })
            )}
          </div>
        </div>
      )}
    </div>
  );
};

export default SearchableSelect;
