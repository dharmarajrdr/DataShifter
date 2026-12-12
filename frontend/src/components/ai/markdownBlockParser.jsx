import React from 'react';
import katex from 'katex';
import { COLORS } from '../../constants/design';
import {
  renderHeading,
  renderBlockquote,
  renderList,
  renderParagraph,
  isTableRow,
  isTableDivider,
  isBlockBoundary,
  MarkdownTable,
} from './markdownBlocks';
import { parseTableBlock } from './markdownTable';

const collectBlockquote = (lines, start) => {
  const quoteLines = [];
  let i = start;
  while (i < lines.length && lines[i].trim().startsWith('>')) {
    quoteLines.push(lines[i].trim().replace(/^>\s?/, ''));
    i++;
  }
  return { quoteLines, nextIdx: i };
};

const collectList = (lines, start, regex) => {
  const items = [];
  let i = start;
  while (i < lines.length && regex.test(lines[i].trim())) {
    items.push(lines[i].trim().replace(regex, ''));
    i++;
  }
  return { items, nextIdx: i };
};

export const parseBlocks = (blockText, segIdx, isUser) => {
  const lines = blockText.split('\n');
  const elements = [];
  let i = 0;

  while (i < lines.length) {
    const trimmed = lines[i].trim();
    if (!trimmed) {
      i++;
      continue;
    }
    if (/^(?: {4}|\t)/.test(lines[i])) {
      const codeLines = [];
      while (i < lines.length && (/^(?: {4}|\t)/.test(lines[i]) || lines[i].trim() === '')) {
        codeLines.push(lines[i].replace(/^(?: {4}|\t)/, ''));
        i++;
      }
      while (codeLines.length > 0 && codeLines[codeLines.length - 1].trim() === '') {
        codeLines.pop();
      }
      elements.push(
        <pre
          key={`${segIdx}-indented-${i}`}
          style={{
            margin: '8px 0',
            padding: '10px 12px',
            borderRadius: '8px',
            background: '#0F172A',
            color: '#E2E8F0',
            fontSize: '12px',
            overflowX: 'auto',
            maxWidth: '100%',
          }}
        >
          <code>{codeLines.join('\n')}</code>
        </pre>
      );
      continue;
    }
    if (trimmed === '$$') {
      const endIdx = lines.findIndex((l, idx) => idx > i && l.trim() === '$$');
      if (endIdx !== -1) {
        const latex = lines.slice(i + 1, endIdx).join('\n').trim();
        const html = katex.renderToString(latex, { displayMode: true, throwOnError: false });
        elements.push(
          <div
            key={`${segIdx}-katex-${i}`}
            className="my-2 overflow-x-auto max-w-full"
            dangerouslySetInnerHTML={{ __html: html }}
          />
        );
        i = endIdx + 1;
        continue;
      }
    }
    if (/^\[[^\]]+\]:\s+\S+/.test(trimmed) && !trimmed.startsWith('[^')) {
      i++;
      continue;
    }
    const fnDefMatch = trimmed.match(/^\[\^([^\]]+)\]:\s+([\s\S]*)$/);
    if (fnDefMatch) {
      elements.push(
        <div key={`${segIdx}-fn-${i}`} style={{ fontSize: '11px', color: isUser ? 'rgba(255,255,255,0.85)' : COLORS.text.secondary, marginTop: '4px' }}>
          <sup style={{ fontWeight: 700, marginRight: '4px' }}>[{fnDefMatch[1]}]</sup>
          {fnDefMatch[2]}
        </div>
      );
      i++;
      continue;
    }
    if (i + 1 < lines.length && /^=+\s*$/.test(lines[i + 1].trim())) {
      elements.push(renderHeading(segIdx, i, 1, trimmed, isUser, elements.length));
      i += 2;
      continue;
    }
    if (
      i + 1 < lines.length &&
      /^-+\s*$/.test(lines[i + 1].trim()) &&
      !isTableRow(trimmed) &&
      !/^[-*•]\s+/.test(trimmed)
    ) {
      elements.push(renderHeading(segIdx, i, 2, trimmed, isUser, elements.length));
      i += 2;
      continue;
    }
    if (/^([-*_])\1{2,}$/.test(trimmed)) {
      const prev = elements[elements.length - 1];
      if (!prev || prev.type !== 'hr') {
        const hrBorder = isUser ? 'rgba(255,255,255,0.25)' : COLORS.border.light;
        elements.push(<hr key={`${segIdx}-hr-${i}`} style={{ border: 'none', borderTop: `1px solid ${hrBorder}`, margin: '8px 0' }} />);
      }
      i++;
      continue;
    }
    const hMatch = trimmed.match(/^(#{1,6})\s+(.*)$/);
    if (hMatch) {
      elements.push(renderHeading(segIdx, i, hMatch[1].length, hMatch[2], isUser, elements.length));
      i++;
      continue;
    }
    if (isTableRow(trimmed) && i + 1 < lines.length && isTableDivider(lines[i + 1])) {
      const { headers, rows, nextIdx } = parseTableBlock(lines, i);
      elements.push(<MarkdownTable key={`${segIdx}-tbl-${i}`} headers={headers} rows={rows} isUser={isUser} />);
      i = nextIdx;
      continue;
    }
    if (trimmed.startsWith('>')) {
      const { quoteLines, nextIdx } = collectBlockquote(lines, i);
      elements.push(renderBlockquote(segIdx, i, quoteLines, isUser));
      i = nextIdx;
      continue;
    }
    if (trimmed.startsWith('<details>')) {
      const endIdx = lines.findIndex((l, idx) => idx >= i && l.trim() === '</details>');
      if (endIdx !== -1) {
        const innerLines = lines.slice(i + 1, endIdx);
        let summaryText = 'Details';
        const bodyLines = [];
        for (const line of innerLines) {
          const sumMatch = line.trim().match(/^<summary>([\s\S]*?)<\/summary>$/);
          if (sumMatch) {
            summaryText = sumMatch[1];
          } else {
            bodyLines.push(line);
          }
        }
        elements.push(
          <details key={`${segIdx}-det-${i}`} style={{ margin: '8px 0', padding: '8px 12px', borderRadius: '8px', border: '1px solid #E2E8F0', background: '#fff' }}>
            <summary style={{ cursor: 'pointer', fontWeight: 600 }}>{summaryText}</summary>
            <div style={{ marginTop: '6px' }}>{parseBlocks(bodyLines.join('\n'), `${segIdx}-det-${i}`, isUser)}</div>
          </details>
        );
        i = endIdx + 1;
        continue;
      }
    }
    if (/^[-*•]\s+/.test(trimmed)) {
      const { items, nextIdx } = collectList(lines, i, /^[-*•]\s+/);
      const isTaskList = items.some((it) => /^\[[ xX]\]\s+/.test(it));
      if (isTaskList) {
        elements.push(
          <ul key={`${segIdx}-task-${i}`} style={{ listStyle: 'none', paddingLeft: '4px', margin: '6px 0' }}>
            {items.map((it, idx) => {
              const taskMatch = it.match(/^\[([ xX])\]\s+([\s\S]*)$/);
              if (!taskMatch) return <li key={idx}>{it}</li>;
              const checked = taskMatch[1].toLowerCase() === 'x';
              return (
                <li key={idx} style={{ display: 'flex', alignItems: 'center', gap: '8px', margin: '3px 0' }}>
                  <input type="checkbox" checked={checked} readOnly style={{ accentColor: '#4F46E5' }} />
                  <span>{taskMatch[2]}</span>
                </li>
              );
            })}
          </ul>
        );
      } else {
        elements.push(renderList(segIdx, i, items, false, isUser));
      }
      i = nextIdx;
      continue;
    }
    if (/^\d+\.\s+/.test(trimmed)) {
      const { items, nextIdx } = collectList(lines, i, /^\d+\.\s+/);
      elements.push(renderList(segIdx, i, items, true, isUser));
      i = nextIdx;
      continue;
    }

    const paraLines = [];
    while (i < lines.length && !isBlockBoundary(lines[i].trim(), lines[i + 1] || '')) {
      const line = lines[i].trim();
      paraLines.push(/^\|[^|]+\|$/.test(line) ? line.replace(/^\|\s*/, '').replace(/\s*\|$/, '') : lines[i]);
      i++;
    }
    elements.push(renderParagraph(segIdx, i, paraLines, isUser, elements.length === 0));
  }
  return elements;
};

