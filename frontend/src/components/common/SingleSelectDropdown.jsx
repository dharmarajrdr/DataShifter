import React, { useState, useRef, useEffect } from 'react';
import { BORDER_RADIUS, COLORS, FONT, SHADOWS, SPACING } from '../../constants/design';

/**
 * Reusable searchable single-select dropdown.
 *
 * @param {Array<{ value: string|number, label: string, sublabel?: string }>} options
 * @param {string|number|null} value
 * @param {Function} onChange
 * @param {string} [placeholder='Select an option...']
 * @param {string} [searchPlaceholder='Search...']
 * @param {boolean} [disabled=false]
 * @param {string} [emptyMessage='No options found']
 * @param {object} [style={}]
 */
const SingleSelectDropdown = ({
  options = [],
  value = null,
  onChange,
  placeholder = 'Select an option...',
  searchPlaceholder = 'Search...',
  disabled = false,
  emptyMessage = 'No options found',
  style = {},
}) => {
  const [isOpen, setIsOpen] = useState(false);
  const [search, setSearch] = useState('');
  const containerRef = useRef(null);

  useEffect(() => {
    const handleClickOutside = (e) => {
      if (containerRef.current && !containerRef.current.contains(e.target)) {
        setIsOpen(false);
      }
    };
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  const selectedOption = options.find((opt) => opt.value === value) || null;
  const filtered = options.filter((opt) => {
    const q = search.trim().toLowerCase();
    if (!q) return true;
    return (
      String(opt.label || '').toLowerCase().includes(q) ||
      String(opt.sublabel || '').toLowerCase().includes(q)
    );
  });

  return (
    <div ref={containerRef} style={{ position: 'relative', minWidth: '220px', ...style }}>
      <button
        type="button"
        disabled={disabled}
        onClick={() => !disabled && setIsOpen((prev) => !prev)}
        aria-haspopup="listbox"
        aria-expanded={isOpen}
        style={{
          width: '100%',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: SPACING.xs,
          padding: `${SPACING.xs} ${SPACING.sm}`,
          background: disabled ? COLORS.background.secondary : COLORS.background.primary,
          border: `1px solid ${COLORS.border.light}`,
          borderRadius: BORDER_RADIUS.sm,
          fontSize: FONT.size.sm,
          color: selectedOption ? COLORS.text.primary : COLORS.text.tertiary,
          cursor: disabled ? 'not-allowed' : 'pointer',
          textAlign: 'left',
        }}
      >
        <span style={{ overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
          {selectedOption ? selectedOption.label : placeholder}
        </span>
        <span style={{ fontSize: FONT.size.xs, color: COLORS.text.tertiary }}>▾</span>
      </button>

      {isOpen && (
        <div
          role="listbox"
          style={{
            position: 'absolute',
            top: 'calc(100% + 4px)',
            left: 0,
            right: 0,
            zIndex: 50,
            background: COLORS.background.primary,
            border: `1px solid ${COLORS.border.light}`,
            borderRadius: BORDER_RADIUS.md,
            boxShadow: SHADOWS.md,
            maxHeight: '240px',
            display: 'flex',
            flexDirection: 'column',
            overflow: 'hidden',
          }}
        >
          <div style={{ padding: SPACING.xs, borderBottom: `1px solid ${COLORS.border.light}` }}>
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder={searchPlaceholder}
              style={{
                width: '100%',
                padding: `${SPACING.xxs} ${SPACING.xs}`,
                border: `1px solid ${COLORS.border.light}`,
                borderRadius: BORDER_RADIUS.sm,
                fontSize: FONT.size.xs,
                outline: 'none',
              }}
            />
          </div>
          <div style={{ overflowY: 'auto', maxHeight: '190px' }}>
            {filtered.length === 0 ? (
              <div style={{ padding: SPACING.sm, fontSize: FONT.size.xs, color: COLORS.text.tertiary, textAlign: 'center' }}>
                {emptyMessage}
              </div>
            ) : (
              filtered.map((opt) => {
                const isSelected = opt.value === value;
                return (
                  <button
                    key={opt.value}
                    type="button"
                    role="option"
                    aria-selected={isSelected}
                    onClick={() => {
                      onChange?.(opt.value);
                      setIsOpen(false);
                      setSearch('');
                    }}
                    style={{
                      width: '100%',
                      display: 'flex',
                      flexDirection: 'column',
                      alignItems: 'flex-start',
                      padding: `${SPACING.xs} ${SPACING.sm}`,
                      background: isSelected ? COLORS.background.secondary : 'transparent',
                      border: 'none',
                      cursor: 'pointer',
                      textAlign: 'left',
                      fontSize: FONT.size.sm,
                      color: COLORS.text.primary,
                    }}
                  >
                    <span>{opt.label}</span>
                    {opt.sublabel && (
                      <span style={{ fontSize: FONT.size.xs, color: COLORS.text.tertiary }}>{opt.sublabel}</span>
                    )}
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

export default SingleSelectDropdown;
