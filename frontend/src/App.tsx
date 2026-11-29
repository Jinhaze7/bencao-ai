import { lazy, Suspense, useCallback, useEffect, useRef, useState } from 'react';
import type { UIEvent } from 'react';
import { App as AntApp, Button, Input, Modal, Spin, Tooltip } from 'antd';
import { MenuOutlined } from '@ant-design/icons';
import type { SenderRef } from '@ant-design/x/es/sender/interface';
import { ApiError, errorMessage, regenerateStream, request, streamReply } from './api';
import AuthDialog from './components/auth/AuthDialog';
import ProfileDialog from './components/auth/ProfileDialog';
import ChangePasswordDialog from './components/auth/ChangePasswordDialog';
import Sidebar from './components/layout/Sidebar';
import SidebarShell from './components/layout/SidebarShell';
import ChatWorkspace from './components/chat/ChatWorkspace';
import type { ChatWorkspaceHandle } from './components/chat/ChatWorkspace';
import { SIDEBAR_STORAGE_KEY, clampSidebarWidth, isAbort, savedSidebar } from './utils';
import { useTheme } from './theme';
import type { AdminSection, ChatMessage, ChatState, Conversation, ConversationDetail, ConversationPage, SessionUser, WebSearchMode } from './types';
import { navigate, usePathname } from './router';

const AdminLayout = lazy(() => import('./components/admin/AdminLayout'));

export default function App() {
  const { message: toast, modal } = AntApp.useApp();
  const { mode: themeMode, setMode: setThemeMode } = useTheme();
  const [user, setUser] = useState<SessionUser | null>(null);
  const [initializing, setInitializing] = useState(true);
  const [workspaceLoading, setWorkspaceLoading] = useState(false);
  const [loadingConversation, setLoadingConversation] = useState(false);
  const [configuration, setConfiguration] = useState<ChatState | null>(null);
  const [conversations, setConversations] = useState<Conversation[]>([]);
  const [nextCursor, setNextCursor] = useState<string | null>(null);
  const [hasMore, setHasMore] = useState(false);
  const [loadingMore, setLoadingMore] = useState(false);
  const [activeId, setActiveId] = useState<number | null>(null);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [draft, setDraft] = useState('');
  const [sending, setSending] = useState(false);
  const [notice, setNotice] = useState('');
  const [webSearch, setWebSearch] = useState<WebSearchMode>('AUTO');
  const [renameTarget, setRenameTarget] = useState<Conversation | null>(null);
  const [renameValue, setRenameValue] = useState('');
  const [renaming, setRenaming] = useState(false);
  const [authOpen, setAuthOpen] = useState(false);
  const [profileOpen, setProfileOpen] = useState(false);
  const [passwordOpen, setPasswordOpen] = useState(false);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [sidebarSettings, setSidebarSettings] = useState(savedSidebar);
  const senderRef = useRef<SenderRef>(null);
  const workspaceRef = useRef<ChatWorkspaceHandle>(null);
  const sendLock = useRef(false);
  const skipLoad = useRef<number | null>(null);
  const generatedTitles = useRef(new Map<number, string>());
  const streamAbort = useRef<AbortController | null>(null);
  const userId = user?.id ?? null;
  const busy = initializing || workspaceLoading || loadingConversation || sending;
  const webSearchConfigured = configuration?.webSearchConfigured ?? false;
  const pathname = usePathname();
  const isAdminRoute = pathname === '/admin' || pathname.startsWith('/admin/');
  const adminSection: AdminSection = pathname.startsWith('/admin/users') ? 'users' : 'knowledge';

  useEffect(() => {
    if (initializing) return;
    if (user === null) {
      if (isAdminRoute) navigate('/');
      return;
    }
    if (user.role !== 0) {
      if (!isAdminRoute) navigate('/admin/knowledge');
    } else if (isAdminRoute) {
      navigate('/');
    }
  }, [initializing, user, isAdminRoute]);
  useEffect(() => {
    try { localStorage.setItem(SIDEBAR_STORAGE_KEY, JSON.stringify(sidebarSettings)); } catch { /* Storage is optional. */ }
  }, [sidebarSettings]);

  useEffect(() => {
    const resize = () => setSidebarSettings(current => ({ ...current, width: clampSidebarWidth(current.width) }));
    window.addEventListener('resize', resize);
    return () => window.removeEventListener('resize', resize);
  }, []);

  function toggleSidebar() {
    setSidebarSettings(current => ({ ...current, collapsed: !current.collapsed }));
  }

  const clearWorkspace = useCallback(() => {
    setProfileOpen(false);
    generatedTitles.current.clear();
    setConversations([]);
    setNextCursor(null);
    setHasMore(false);
    setActiveId(null);
    setMessages([]);
    setConfiguration(null);
    setWebSearch('AUTO');
  }, []);

  const reportError = useCallback((reason: unknown) => {
    if (isAbort(reason)) return;
    setNotice(errorMessage(reason));
    if (reason instanceof ApiError && reason.status === 401) {
      setUser(null);
      clearWorkspace();
      setAuthOpen(true);
    }
  }, [clearWorkspace]);

  const withGeneratedTitles = useCallback((list: Conversation[]) => {
    // 较早发出的列表请求不能用旧标题覆盖刚收到的推送。
    return list.map(item => {
      const title = generatedTitles.current.get(item.id);
      return title === undefined ? item : { ...item, title };
    });
  }, []);

  const loadWorkspace = useCallback(async (account: SessionUser, signal?: AbortSignal) => {
    if (account.role !== 0) {
      return;
    }
    setWorkspaceLoading(true);
    try {
      const [state, page] = await Promise.all([
        request<ChatState>('/api/chat', { signal }),
        request<ConversationPage>('/api/chat/conversations', { signal }),
      ]);
      if (signal?.aborted) return;
      setConfiguration(state);
      setConversations(withGeneratedTitles(page.items));
      setNextCursor(page.nextCursor);
      setHasMore(page.hasMore);
      // 始终从「新对话」开始，历史对话需用户手动点选。
      setActiveId(null);
    } finally {
      if (!signal?.aborted) setWorkspaceLoading(false);
    }
  }, [withGeneratedTitles]);

  /** 用最新的第一页刷新已加载的会话：新会话置顶、标题就地更新，已加载的更早分页保留。 */
  const mergeFirstConversationPage = useCallback((page: ConversationPage) => {
    setConversations(current => {
      const existing = new Map(current.map(item => [item.id, item]));
      const fetchedIds = new Set(page.items.map(item => item.id));
      return withGeneratedTitles([
        ...page.items.map(item => ({ ...existing.get(item.id), ...item })),
        ...current.filter(item => !fetchedIds.has(item.id)),
      ]);
    });
    setNextCursor(page.nextCursor);
    setHasMore(page.hasMore);
  }, [withGeneratedTitles]);

  const refreshConversations = useCallback(async () => {
    mergeFirstConversationPage(await request<ConversationPage>('/api/chat/conversations'));
  }, [mergeFirstConversationPage]);

  const loadMoreConversations = useCallback(async () => {
    if (nextCursor === null || loadingMore || workspaceLoading) return;
    setLoadingMore(true);
    try {
      const page = await request<ConversationPage>(`/api/chat/conversations?cursor=${encodeURIComponent(nextCursor)}`);
      setConversations(current => {
        const known = new Set(current.map(item => item.id));
        return withGeneratedTitles([...current, ...page.items.filter(item => !known.has(item.id))]);
      });
      setNextCursor(page.nextCursor);
      setHasMore(page.hasMore);
    } catch (reason) {
      reportError(reason);
    } finally {
      setLoadingMore(false);
    }
  }, [nextCursor, loadingMore, workspaceLoading, withGeneratedTitles, reportError]);

  useEffect(() => {
    const controller = new AbortController();
    (async () => {
      try {
        const account = await request<SessionUser>('/api/auth/me', { signal: controller.signal });
        if (controller.signal.aborted) return;
        setUser(account);
        await loadWorkspace(account, controller.signal);
      } catch (reason) {
        if (isAbort(reason) || controller.signal.aborted) return;
        if (!(reason instanceof ApiError && reason.status === 401)) setNotice(errorMessage(reason));
      } finally {
        if (!controller.signal.aborted) setInitializing(false);
      }
    })();
    return () => controller.abort();
  }, [loadWorkspace]);

  useEffect(() => {
    if (activeId === null || userId === null) {
      setMessages([]);
      setLoadingConversation(false);
      return;
    }
    if (skipLoad.current === activeId) {
      skipLoad.current = null;
      return;
    }
    const controller = new AbortController();
    setLoadingConversation(true);
    setMessages([]);
    request<ConversationDetail>(`/api/chat/conversations/${activeId}`, { signal: controller.signal })
      .then(detail => { if (!controller.signal.aborted) setMessages(detail.messages); })
      .catch(reason => { if (!controller.signal.aborted) reportError(reason); })
      .finally(() => { if (!controller.signal.aborted) setLoadingConversation(false); });
    return () => controller.abort();
  }, [activeId, userId, reportError]);

  function onHistoryScroll(event: UIEvent<HTMLDivElement>) {
    const list = event.currentTarget;
    if (!hasMore || loadingMore || workspaceLoading) return;
    if (list.scrollTop + list.clientHeight < list.scrollHeight - 60) return;
    void loadMoreConversations();
  }

  function startNewChat() {
    if (busy) return;
    setActiveId(null);
    setMessages([]);
    setNotice('');
    setDraft('');
    setDrawerOpen(false);
    senderRef.current?.focus();
  }

  function stopGeneration() {
    streamAbort.current?.abort();
  }

  function copyAnswer(content: string) {
    if (navigator.clipboard?.writeText) {
      navigator.clipboard.writeText(content).then(
        () => void toast.success('已复制回答'),
        () => void toast.error('复制失败，请手动复制'),
      );
    } else {
      void toast.error('当前浏览器不支持一键复制');
    }
  }

  async function submit(value: string) {
    const question = value.trim();
    if (!question || sendLock.current || busy) return;
    if (question.length > 4000) { setNotice('问题最多 4000 个字符，请精简后再发送。'); return; }
    if (!user) { setAuthOpen(true); return; }
    if (user.role !== 0) { setNotice('请使用普通用户账号进行知识问答。'); return; }
    if (!configuration?.configured) { setNotice('模型尚未配置，请在服务端配置 API Key 后重启服务。'); return; }
    sendLock.current = true;
    setSending(true);
    setNotice('');
    setDraft('');
    const questionId = `user-${crypto.randomUUID()}`;
    const pendingId = `pending-${crypto.randomUUID()}`;
    const controller = new AbortController();
    streamAbort.current = controller;
    let succeeded = false;
    try {
      let id = activeId;
      if (id === null) {
        const created = await request<Conversation>('/api/chat/conversations', { method: 'POST' });
        id = created.id;
        skipLoad.current = id;
        setConversations(list => [created, ...list]);
        setActiveId(id);
      }
      if (messages.length === 0) workspaceRef.current?.captureStartBounds();
      setMessages(list => [...list, { id: questionId, role: 'user', content: question }, { id: pendingId, role: 'assistant', content: '', state: 'pending' }]);
      const result = await streamReply(id, question, delta => {
        setMessages(list => list.map(item => item.id === pendingId
          ? { ...item, content: item.content + delta, state: undefined } : item));
      }, webSearch, controller.signal);
      setMessages(list => list.map(item => item.id === pendingId
        ? { ...item, content: result.reply, citations: result.citations, state: undefined } : item));
      succeeded = true;
    } catch (reason) {
      if (isAbort(reason)) {
        // 停止生成：保留已生成的部分内容，未生成内容时移除占位气泡。
        setMessages(list => list.flatMap(item => {
          if (item.id !== pendingId) return [item];
          return item.content ? [{ ...item, state: undefined }] : [];
        }));
        setNotice('已停止生成，本次回答未保存。');
      } else {
        setMessages(list => list.filter(item => item.id !== questionId && item.id !== pendingId));
        setDraft(current => current || question);
        reportError(reason);
      }
    } finally {
      streamAbort.current = null;
      sendLock.current = false;
      setSending(false);
    }
    if (succeeded) {
      try { await refreshConversations(); } catch (reason) { reportError(reason); }
      senderRef.current?.focus();
    }
  }

  async function regenerateAnswer() {
    if (sendLock.current || busy || sending) return;
    if (!user || user.role !== 0) return;
    if (!configuration?.configured) { setNotice('模型尚未配置，请在服务端配置 API Key 后重启服务。'); return; }
    if (activeId === null) return;
    let lastAssistant = -1;
    for (let i = messages.length - 1; i >= 0; i--) {
      if (messages[i].role === 'assistant') { lastAssistant = i; break; }
    }
    if (lastAssistant < 0) return;
    const target = messages[lastAssistant];
    const pendingId = target.id;
    const controller = new AbortController();
    streamAbort.current = controller;
    sendLock.current = true;
    setSending(true);
    setNotice('');
    let succeeded = false;
    try {
      setMessages(list => list.map(item => item.id === pendingId
        ? { ...item, content: '', citations: [], state: 'pending' } : item));
      const result = await regenerateStream(activeId, delta => {
        setMessages(list => list.map(item => item.id === pendingId
          ? { ...item, content: item.content + delta, state: undefined } : item));
      }, webSearch, controller.signal);
      setMessages(list => list.map(item => item.id === pendingId
        ? { ...item, content: result.reply, citations: result.citations, state: undefined } : item));
      succeeded = true;
    } catch (reason) {
      if (isAbort(reason)) {
        setMessages(list => list.map(item => item.id === pendingId ? target : item));
        setNotice('已停止生成，保留原回答。');
      } else {
        setMessages(list => list.map(item => item.id === pendingId ? target : item));
        reportError(reason);
      }
    } finally {
      streamAbort.current = null;
      sendLock.current = false;
      setSending(false);
    }
    if (succeeded) {
      try { await refreshConversations(); } catch (reason) { reportError(reason); }
    }
  }

  function openRename(id: number) {
    const target = conversations.find(item => item.id === id);
    if (!target) return;
    setRenameTarget(target);
    setRenameValue(target.title);
  }

  async function saveRename() {
    if (!renameTarget) return;
    const title = renameValue.trim();
    if (!title) { void toast.warning('标题不能为空'); return; }
    if (title === renameTarget.title) { setRenameTarget(null); return; }
    setRenaming(true);
    try {
      const updated = await request<Conversation>(`/api/chat/conversations/${renameTarget.id}`, { method: 'PATCH', body: { title } });
      setConversations(list => list.map(item => item.id === updated.id ? updated : item));
      setRenameTarget(null);
      void toast.success('对话已重命名');
    } catch (reason) {
      reportError(reason);
    } finally {
      setRenaming(false);
    }
  }

  function deleteConversation(id: number) {
    modal.confirm({
      centered: true,
      title: '删除这段对话？',
      content: '对话及其中的消息将被删除，删除后无法恢复。',
      okText: '删除', cancelText: '保留', okButtonProps: { danger: true },
      async onOk() {
        try {
          await request(`/api/chat/conversations/${id}`, { method: 'DELETE' });
          const remaining = conversations.filter(item => item.id !== id);
          setConversations(remaining);
          if (remaining.length === 0) void loadMoreConversations();
          if (activeId === id) {
            setActiveId(remaining[0]?.id ?? null);
          }
          void toast.success('对话已删除');
        } catch (reason) {
          reportError(reason);
          throw reason;
        }
      },
    });
  }

  function logout() {
    // 本地优先退出：立即清理界面，服务端会话后台撤销，不阻塞。
    setUser(null);
    clearWorkspace();
    setDraft('');
    setNotice('');
    void toast.success('已退出登录');
    void request('/api/auth/logout', { method: 'POST', keepalive: true }).catch(() => undefined);
  }

  async function loggedIn(account: SessionUser) {
    setAuthOpen(false);
    setUser(account);
    setNotice('');
    clearWorkspace();
    try { await loadWorkspace(account); } catch (reason) { reportError(reason); }
  }

  function handlePasswordChanged() {
    // 修改密码成功后服务端已强制所有会话下线，本地直接清理并引导重新登录。
    setPasswordOpen(false);
    setProfileOpen(false);
    setUser(null);
    clearWorkspace();
    setDraft('');
    setNotice('');
    void toast.success('密码已修改，请使用新密码重新登录');
    setAuthOpen(true);
  }

  const activeTitle = conversations.find(item => item.id === activeId)?.title || '新对话';
  const sidebar = <Sidebar user={user} initializing={initializing} workspaceLoading={workspaceLoading} busy={busy} conversations={conversations} activeId={activeId} hasMore={hasMore} loadingMore={loadingMore} themeMode={themeMode} onThemeModeChange={setThemeMode} onToggleSidebar={toggleSidebar} onStartNewChat={startNewChat} onHistoryScroll={onHistoryScroll} onLoadMore={() => void loadMoreConversations()} onSelect={id => { setActiveId(id); setNotice(''); setDrawerOpen(false); }} onDelete={deleteConversation} onRename={openRename} onProfile={() => { setDrawerOpen(false); setProfileOpen(true); }} onChangePassword={() => { setDrawerOpen(false); setPasswordOpen(true); }} onLogout={() => void logout()} onLogin={() => setAuthOpen(true)} />;

  const adminFallback = <div className="app-shell"><main className="main-panel" style={{ alignItems: 'center', justifyContent: 'center' }}><Spin size="large" /></main></div>;

  return <>
    {user !== null && user.role !== 0
      ? <Suspense fallback={adminFallback}>
          <AdminLayout user={user} section={adminSection} themeMode={themeMode} onThemeModeChange={setThemeMode} onNavigate={key => navigate(key === 'users' ? '/admin/users' : '/admin/knowledge')} onProfile={() => setProfileOpen(true)} onChangePassword={() => setPasswordOpen(true)} onLogout={() => void logout()} />
        </Suspense>
      : <div className="app-shell">
        <SidebarShell collapsed={sidebarSettings.collapsed} width={sidebarSettings.width} drawerOpen={drawerOpen} onWidthChange={width => setSidebarSettings(current => ({ ...current, width }))} onDrawerClose={() => setDrawerOpen(false)}>{sidebar}</SidebarShell>
        <main className="main-panel">
          <header className="topbar"><div className="topbar-location">
            {sidebarSettings.collapsed && <Tooltip title="展开对话列表">
              <Button className="sidebar-toggle" type="text" icon={<img src="/icons/sidebar-toggle.svg" width={24} height={24} alt="" />} aria-label="展开对话列表" aria-expanded={false} aria-controls="conversation-sidebar" onClick={toggleSidebar} />
            </Tooltip>}
            <Button className="mobile-menu" type="text" icon={<MenuOutlined />} aria-label="打开对话列表" onClick={() => setDrawerOpen(true)} /><img className="mobile-brand" src="/icon.svg" alt="" /><span className="conversation-title" title={activeTitle}>{activeTitle}</span></div></header>
          <ChatWorkspace ref={workspaceRef} user={user} initializing={initializing} workspaceLoading={workspaceLoading} loadingConversation={loadingConversation} messages={messages} sending={sending} notice={notice} configuration={configuration} draft={draft} busy={busy} webSearch={webSearch} webSearchConfigured={webSearchConfigured} senderRef={senderRef} onDraftChange={setDraft} onSubmit={submit} onWebSearchChange={setWebSearch} onStop={stopGeneration} onCopy={copyAnswer} onRegenerate={() => void regenerateAnswer()} onNoticeClose={() => setNotice('')} />
        </main>
      </div>}
    <AuthDialog open={authOpen} onClose={() => setAuthOpen(false)} onSuccess={account => void loggedIn(account)} />
    {user && <ProfileDialog open={profileOpen} user={user} onClose={() => setProfileOpen(false)} onSuccess={account => { setUser(account); setProfileOpen(false); void toast.success('个人信息已更新'); }} onSessionExpired={reason => { setProfileOpen(false); reportError(reason); }} />}
    {user && <ChangePasswordDialog open={passwordOpen} user={user} onClose={() => setPasswordOpen(false)} onPasswordChanged={handlePasswordChanged} onSessionExpired={reason => { setPasswordOpen(false); reportError(reason); }} />}
    <Modal
      open={renameTarget !== null}
      title="重命名对话"
      centered
      okText="保存"
      cancelText="取消"
      confirmLoading={renaming}
      okButtonProps={{ disabled: !renameValue.trim() || renaming }}
      onCancel={() => setRenameTarget(null)}
      onOk={() => void saveRename()}
    >
      <Input value={renameValue} maxLength={40} showCount placeholder="输入对话标题" onChange={event => setRenameValue(event.target.value)} autoFocus />
    </Modal>
  </>;
}

