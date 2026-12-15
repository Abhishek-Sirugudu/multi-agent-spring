import { describe, expect, it } from 'vitest';
import { renderSafeMarkdown } from '../utils/markdown';

describe('renderSafeMarkdown', () => {
  it('renders img onerror XSS payload inert', () => {
    const html = renderSafeMarkdown('Hello <img src=x onerror=alert(1)> world');
    expect(html).not.toContain('<img');
    expect(html).toContain('&lt;img');
  });

  it('renders script tag inert', () => {
    const html = renderSafeMarkdown('<script>alert(1)</script>safe');
    expect(html).not.toContain('<script');
    expect(html).toContain('safe');
  });

  it('adds rel=noopener noreferrer and target=_blank to links', () => {
    const html = renderSafeMarkdown('[Docs](https://example.com)');
    expect(html).toContain('href="https://example.com"');
    expect(html).toContain('rel="noopener noreferrer"');
    expect(html).toContain('target="_blank"');
  });
});
