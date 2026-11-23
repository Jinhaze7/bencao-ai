import { memo } from 'react';
import XMarkdown, { type ComponentProps } from '@ant-design/x-markdown';
import type { Config } from 'dompurify';

const sanitizeConfig: Config = {
  ALLOWED_TAGS: ['a', 'blockquote', 'br', 'code', 'del', 'em', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'hr', 'img', 'input', 'li', 'ol', 'p', 'pre', 'strong', 'table', 'tbody', 'td', 'th', 'thead', 'tr', 'ul'],
  ALLOWED_ATTR: ['href', 'title', 'src', 'alt', 'class', 'start', 'align', 'colspan', 'rowspan', 'type', 'checked', 'disabled'],
  ALLOW_DATA_ATTR: false,
  ALLOW_ARIA_ATTR: false,
};

function safeUrl(value: string | undefined, protocols: string[]) {
  if (!value) return undefined;
  try {
    const url = new URL(value, window.location.href);
    return protocols.includes(url.protocol) ? url.href : undefined;
  } catch {
    return undefined;
  }
}

function attributes(node: ComponentProps['domNode']): Record<string, string> {
  return 'attribs' in node ? node.attribs : {};
}

function MarkdownLink({ children, domNode }: ComponentProps) {
  const attrs = attributes(domNode);
  const href = safeUrl(attrs.href, ['http:', 'https:', 'mailto:']);
  return <a href={href} title={attrs.title} target={href ? '_blank' : undefined} rel="noopener noreferrer">{children}</a>;
}

function MarkdownTable({ children }: ComponentProps) {
  return <div className="markdown-table" tabIndex={0} role="region" aria-label="回复表格，可横向滚动"><table>{children}</table></div>;
}

function MarkdownImage({ domNode }: ComponentProps) {
  const attrs = attributes(domNode);
  const src = safeUrl(attrs.src, ['http:', 'https:']);
  return src ? <img src={src} alt={attrs.alt ?? ''} title={attrs.title} loading="lazy" decoding="async" referrerPolicy="no-referrer" /> : <span>{attrs.alt}</span>;
}

function TaskCheckbox({ domNode }: ComponentProps) {
  const attrs = attributes(domNode);
  return attrs.type === 'checkbox' ? <input type="checkbox" checked={'checked' in attrs} disabled readOnly aria-label="任务状态" /> : null;
}

const components = { a: MarkdownLink, table: MarkdownTable, img: MarkdownImage, input: TaskCheckbox };
const config = { gfm: true, breaks: true };

export default memo(function Markdown({ content }: { content: string }) {
  return <XMarkdown className="reply-markdown" content={content} config={config} escapeRawHtml dompurifyConfig={sanitizeConfig} components={components} />;
});
