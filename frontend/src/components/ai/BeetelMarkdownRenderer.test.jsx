import React from 'react';
import { createRoot } from 'react-dom/client';
import { act } from 'react';
import BeetelMarkdownRenderer from './BeetelMarkdownRenderer';

jest.mock('./MermaidCodeBlock', () => () => <div data-testid="mermaid-block" />);

const renderMd = (content) => {
  const container = document.createElement('div');
  document.body.appendChild(container);
  const root = createRoot(container);
  act(() => {
    root.render(<BeetelMarkdownRenderer content={content} />);
  });
  return {
    container,
    unmount: () => {
      act(() => root.unmount());
      container.remove();
    },
  };
};

describe('BeetelMarkdownRenderer', () => {
  test('renders 4-backtick code fences containing triple backticks', () => {
    const md = '````\n```\nNested triple backticks\n```\n````';
    const { container, unmount } = renderMd(md);
    expect(container.textContent).toContain('Nested triple backticks');
    expect(container.querySelector('pre')).not.toBeNull();
    unmount();
  });

  test('renders horizontal rules and collapses consecutive dividers', () => {
    const { container, unmount } = renderMd('Above\n\n---\n\n***\n\n___\n\nBelow');
    expect(container.querySelectorAll('hr').length).toBe(1);
    unmount();
  });

  test('renders task lists (- [x] and - [ ])', () => {
    const { container, unmount } = renderMd('- [x] Checked task\n- [ ] Unchecked task');
    const checkboxes = container.querySelectorAll('input[type="checkbox"]');
    expect(checkboxes.length).toBe(2);
    expect(checkboxes[0].checked).toBe(true);
    expect(checkboxes[1].checked).toBe(false);
    unmount();
  });

  test('renders images, autolinks, strikethrough, sub, sup', () => {
    const md = '![Placeholder](https://placehold.co/320x120/png?text=MD+Test)\n\n<https://www.openai.com>\n\n~~strike~~ <sub>sub</sub> <sup>sup</sup>';
    const { container, unmount } = renderMd(md);
    const img = container.querySelector('img');
    expect(img).not.toBeNull();
    expect(img.getAttribute('src')).toBe('https://placehold.co/320x120/png?text=MD+Test');
    const link = container.querySelector('a[href="https://www.openai.com"]');
    expect(link).not.toBeNull();
    expect(container.querySelector('del')).not.toBeNull();
    expect(container.querySelector('sub')).not.toBeNull();
    expect(container.querySelector('sup')).not.toBeNull();
    unmount();
  });

  test('renders <details> and <summary> blocks', () => {
    const md = '<details>\n<summary>Toggle Details</summary>\n\nHidden content.\n\n</details>';
    const { container, unmount } = renderMd(md);
    expect(container.querySelector('details')).not.toBeNull();
    expect(container.querySelector('summary')?.textContent).toBe('Toggle Details');
    expect(container.textContent).toContain('Hidden content.');
    unmount();
  });

  test('renders wide table inside overflow-x-auto max-w-full wrapper', () => {
    const md = '| Col1 | Col2 | Col3 | Col4 | Col5 | Col6 | Col7 |\n|------|------|------|------|------|------|------|\n| A1 | B1 | C1 | D1 | E1 | F1 | G1 |';
    const { container, unmount } = renderMd(md);
    const wrapper = container.querySelector('.overflow-x-auto');
    expect(wrapper).not.toBeNull();
    expect(wrapper.className).toContain('max-w-full');
    expect(container.querySelectorAll('th').length).toBe(7);
    unmount();
  });

  test('renders H5, H6, and Setext H1/H2 headings without raw markers', () => {
    const md = '##### H5 Heading\n###### H6 Heading\n\nSetext H1\n========\n\nSetext H2\n--------';
    const { container, unmount } = renderMd(md);
    expect(container.textContent).toContain('H5 Heading');
    expect(container.textContent).toContain('H6 Heading');
    expect(container.textContent).toContain('Setext H1');
    expect(container.textContent).toContain('Setext H2');
    expect(container.textContent).not.toContain('#####');
    expect(container.textContent).not.toContain('======');
    expect(container.textContent).not.toContain('------');
    unmount();
  });

  test('renders block LaTeX with KaTeX, strips ref definitions, and renders footnotes', () => {
    const md = '$$\n\\sum_{i=1}^{n} i = \\frac{n(n+1)}{2}\n$$\n\n[ref]: https://reference.example.com\n\n[^1]: This is the first footnote.\n[^long]: Longer footnote.';
    const { container, unmount } = renderMd(md);
    expect(container.querySelector('.katex')).not.toBeNull();
    expect(container.textContent).not.toContain('https://reference.example.com');
    expect(container.textContent).toContain('[1]');
    expect(container.textContent).toContain('This is the first footnote.');
    expect(container.textContent).toContain('[long]');
    unmount();
  });

  test('renders 4-space indented code blocks', () => {
    const md = '    Indented code block line 1\n    Indented code block line 2';
    const { container, unmount } = renderMd(md);
    const pre = container.querySelector('pre');
    expect(pre).not.toBeNull();
    expect(pre.textContent).toContain('Indented code block line 1');
    expect(pre.textContent).toContain('Indented code block line 2');
    unmount();
  });
});
