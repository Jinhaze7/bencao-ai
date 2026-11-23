const SIDEBAR_MIN_WIDTH = 218;
const SIDEBAR_DEFAULT_WIDTH = 250;
const SIDEBAR_STORAGE_KEY = 'herbal:sidebar';

export function savedConversation(userId: number) {
  try { return sessionStorage.getItem(`herbal:conversation:${userId}`); } catch { return null; }
}

export function rememberConversation(userId: number, id: number | null) {
  try { sessionStorage.setItem(`herbal:conversation:${userId}`, id === null ? 'draft' : String(id)); } catch { /* Storage is optional. */ }
}

export function isAbort(error: unknown) { return error instanceof DOMException && error.name === 'AbortError'; }

export function sidebarMaxWidth() {
  return Math.max(SIDEBAR_MIN_WIDTH, Math.min(480, window.innerWidth - 480));
}

export function clampSidebarWidth(width: number) {
  return Math.max(SIDEBAR_MIN_WIDTH, Math.min(sidebarMaxWidth(), width));
}

export function savedSidebar() {
  try {
    const saved = JSON.parse(localStorage.getItem(SIDEBAR_STORAGE_KEY) || 'null');
    return {
      width: clampSidebarWidth(typeof saved?.width === 'number' && Number.isFinite(saved.width) ? saved.width : SIDEBAR_DEFAULT_WIDTH),
      collapsed: saved?.collapsed === true,
    };
  } catch {
    return { width: clampSidebarWidth(SIDEBAR_DEFAULT_WIDTH), collapsed: false };
  }
}

export { SIDEBAR_MIN_WIDTH, SIDEBAR_DEFAULT_WIDTH, SIDEBAR_STORAGE_KEY };
