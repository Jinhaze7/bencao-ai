import type { Citation, UploadedImage, WebSearchMode } from './types';

export class ApiError extends Error {
  constructor(public status: number, message: string) {
    super(message);
    this.name = 'ApiError';
  }
}

export async function request<T>(
  path: string,
  options: { method?: string; body?: unknown; signal?: AbortSignal; keepalive?: boolean } = {},
): Promise<T> {
  const method = options.method ?? 'GET';
  const isFormData = options.body instanceof FormData;
  const headers = new Headers({ Accept: 'application/json' });
  if (options.body !== undefined && !isFormData) headers.set('Content-Type', 'application/json');
  const response = await fetch(path, {
    method,
    credentials: 'same-origin',
    headers,
    signal: options.signal,
    keepalive: options.keepalive,
    body: isFormData ? options.body as FormData : options.body === undefined ? undefined : JSON.stringify(options.body),
  });
  if (response.status === 204) return undefined as T;
  const result = await response.json().catch(() => null);
  if (!response.ok) {
    throw new ApiError(response.status, result?.message || `请求失败（${response.status}），请稍后重试。`);
  }
  if (result === null) throw new ApiError(502, '服务返回了无法识别的数据，请稍后重试。');
  return result as T;
}

export function errorMessage(error: unknown): string {
  return error instanceof TypeError
    ? '暂时无法连接服务，请检查网络和后端服务后重试。'
    : error instanceof Error ? error.message : '操作失败，请稍后重试。';
}

function imageFormData(file: File): FormData {
  if (file.size === 0) throw new ApiError(400, '请选择非空的图片文件');
  if (file.size > 10 * 1024 * 1024) throw new ApiError(413, '图片不能超过 10 MB');
  if (file.type && !['image/png', 'image/jpeg', 'image/gif', 'image/webp'].includes(file.type)) {
    throw new ApiError(415, '仅支持 PNG、JPEG、GIF、WebP 图片');
  }
  const body = new FormData();
  body.append('file', file);
  return body;
}

export async function uploadImage(file: File, signal?: AbortSignal): Promise<UploadedImage> {
  return request<UploadedImage>('/api/uploads/images', { method: 'POST', body: imageFormData(file), signal });
}

export interface StreamReplyResult {
  reply: string;
  citations: Citation[];
}

/** POST + SSE：保留 Cookie 与同源校验，按完整事件解析任意网络分块。 */
async function sseReply(
  path: string,
  body: unknown,
  onDelta: (delta: string) => void,
  signal?: AbortSignal,
): Promise<StreamReplyResult> {
  const response = await fetch(path, {
    method: 'POST',
    credentials: 'same-origin',
    headers: {
      Accept: 'text/event-stream',
      'Content-Type': 'application/json',
    },
    body: JSON.stringify(body),
    signal,
  });
  if (!response.ok) {
    const result = await response.json().catch(() => null);
    throw new ApiError(response.status, result?.message || `请求失败（${response.status}），请稍后重试。`);
  }
  if (!response.body || !response.headers.get('content-type')?.includes('text/event-stream')) {
    throw new ApiError(502, '服务未返回流式回答，请稍后重试。');
  }
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';
  let event = '';
  let data: string[] = [];
  function dispatch(): StreamReplyResult | undefined {
    const payload = data.join('\n');
    const name = event;
    event = '';
    data = [];
    if (!payload || !['delta', 'done', 'error'].includes(name)) return;
    let result;
    try { result = JSON.parse(payload); }
    catch { throw new ApiError(502, '流式回答数据异常，请重试。'); }
    if (name === 'error') throw new ApiError(result.status || 502, result.message || '回答生成失败，请重试。');
    if (name === 'delta' && typeof result.delta === 'string') onDelta(result.delta);
    if (name === 'done' && typeof result.reply === 'string') {
      return { reply: result.reply, citations: Array.isArray(result.citations) ? result.citations : [] };
    }
  }
  try {
    while (true) {
      const chunk = await reader.read();
      buffer += decoder.decode(chunk.value, { stream: !chunk.done });
      let end: number;
      while ((end = buffer.indexOf('\n')) !== -1) {
        const line = buffer.slice(0, end).replace(/\r$/, '');
        buffer = buffer.slice(end + 1);
        if (line === '') {
          const result = dispatch();
          if (result !== undefined) return result;
        } else if (line.startsWith('event:')) event = line.slice(6).trim();
        else if (line.startsWith('data:')) data.push(line.slice(5).replace(/^ /, ''));
      }
      if (chunk.done) throw new ApiError(502, '回答连接中断，本次问答可能未保存，请重新打开对话确认后重试。');
    }
  } finally {
    await reader.cancel().catch(() => undefined);
    reader.releaseLock();
  }
}

export function streamReply(
  conversationId: number,
  message: string,
  onDelta: (delta: string) => void,
  webSearch: WebSearchMode = 'AUTO',
  signal?: AbortSignal,
): Promise<StreamReplyResult> {
  return sseReply(`/api/chat/conversations/${conversationId}/messages/stream`, { message, webSearch }, onDelta, signal);
}

export function regenerateStream(
  conversationId: number,
  onDelta: (delta: string) => void,
  webSearch: WebSearchMode = 'AUTO',
  signal?: AbortSignal,
): Promise<StreamReplyResult> {
  return sseReply(`/api/chat/conversations/${conversationId}/regenerate/stream`, { webSearch }, onDelta, signal);
}
