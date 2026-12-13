import React from 'react';
import { COLORS, FONT, BORDER_RADIUS } from '../../constants/design';

/**
 * Parses inline markdown tokens:
 * - `inline code`
 * - **bold** or __bold__
 * - *italic* or _italic_
 * - ~~strikethrough~~
 * - [link text](url)
 */
export const renderInline = (text, isUserBubble = false) => {
  if (!text) return null;

  const tokenRegex = /(`[^`]+`|!\[[^\]]*\]\([^)]+\)|<(?:https?:\/\/|mailto:)[^>]+>|<sub>[\s\S]*?<\/sub>|<sup>[\s\S]*?<\/sup>|\*\*\*[^*]+\*\*\*|\*\*[^*]+\*\*|__[^_]+__|~~[^~]+~~|\[[^\]]+\]\([^)]+\)|\*[^*\n]+\*|_[^_\n]+_)/g;
  const parts = String(text).split(tokenRegex);

  return parts.map((part, idx) => {
    if (!part) return null;

    if (part.startsWith('`') && part.endsWith('`') && part.length >= 2) {
      return (
        <code
          key={idx}
          style={{
            fontFamily: FONT.mono || 'ui-monospace, monospace',
            fontSize: '0.88em',
            padding: '1px 5px',
            borderRadius: BORDER_RADIUS.sm,
            background: isUserBubble ? 'rgba(15, 23, 42, 0.08)' : '#F1EFE8',
            color: isUserBubble ? '#1E293B' : '#4338CA',
            border: isUserBubble ? 'none' : `1px solid ${COLORS.border.light}`,
          }}
        >
          {part.slice(1, -1)}
        </code>
      );
    }

    if (part.startsWith('***') && part.endsWith('***') && part.length >= 6) {
      return (
        <strong key={idx} style={{ fontWeight: 700 }}>
          <em>{renderInline(part.slice(3, -3), isUserBubble)}</em>
        </strong>
      );
    }

    const imgMatch = part.match(/^!\[([^\]]*)\]\(([^)]+)\)$/);
    if (imgMatch) {
      return (
        <img
          key={idx}
          src={imgMatch[2]}
          alt={imgMatch[1]}
          style={{ maxWidth: '100%', borderRadius: BORDER_RADIUS.md, margin: '6px 0', display: 'block' }}
        />
      );
    }

    const autoLinkMatch = part.match(/^<((?:https?:\/\/|mailto:)[^>]+)>$/);
    if (autoLinkMatch) {
      const href = autoLinkMatch[1];
      const label = href.startsWith('mailto:') ? href.slice(7) : href;
      return (
        <a
          key={idx}
          href={href}
          target={href.startsWith('mailto:') ? undefined : '_blank'}
          rel={href.startsWith('mailto:') ? undefined : 'noopener noreferrer'}
          style={{ color: isUserBubble ? '#1E3A8A' : COLORS.brand.primary, textDecoration: 'underline' }}
        >
          {label}
        </a>
      );
    }

    const subMatch = part.match(/^<sub>([\s\S]*?)<\/sub>$/);
    if (subMatch) {
      return <sub key={idx}>{renderInline(subMatch[1], isUserBubble)}</sub>;
    }

    const supMatch = part.match(/^<sup>([\s\S]*?)<\/sup>$/);
    if (supMatch) {
      return <sup key={idx}>{renderInline(supMatch[1], isUserBubble)}</sup>;
    }

    if (
      (part.startsWith('**') && part.endsWith('**') && part.length >= 4) ||
      (part.startsWith('__') && part.endsWith('__') && part.length >= 4)
    ) {
      return (
        <strong
          key={idx}
          className={`font-bold ${isUserBubble ? 'text-indigo-950 font-bold' : 'text-slate-900 font-bold'}`}
          style={{ fontWeight: 700 }}
        >
          {renderInline(part.slice(2, -2), isUserBubble)}
        </strong>
      );
    }

    if (part.startsWith('~~') && part.endsWith('~~') && part.length >= 4) {
      return <del key={idx}>{renderInline(part.slice(2, -2), isUserBubble)}</del>;
    }

    const linkMatch = part.match(/^\[([^\]]+)\]\(([^)]+)\)$/);
    if (linkMatch) {
      return (
        <a
          key={idx}
          href={linkMatch[2]}
          target="_blank"
          rel="noopener noreferrer"
          style={{
            color: isUserBubble ? '#fff' : COLORS.brand.primary,
            textDecoration: 'underline',
            fontWeight: FONT.weight.medium,
          }}
        >
          {linkMatch[1]}
        </a>
      );
    }

    if (
      (part.startsWith('*') && part.endsWith('*') && part.length >= 2) ||
      (part.startsWith('_') && part.endsWith('_') && part.length >= 2)
    ) {
      return <em key={idx}>{renderInline(part.slice(1, -1), isUserBubble)}</em>;
    }

    return <React.Fragment key={idx}>{part}</React.Fragment>;
  });
};

