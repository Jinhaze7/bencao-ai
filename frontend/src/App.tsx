import { useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import type { CSSProperties, UIEvent } from 'react';
import { App as AntApp, Alert, Avatar, Button, Drawer, Dropdown, Skeleton, Spin, Tooltip } from 'antd';
import { Bubble, Conversations, Sender, Welcome } from '@ant-design/x';
import type { BubbleListProps } from '@ant-design/x/es/bubble/interface';
import type { SenderRef } from '@ant-design/x/es/sender/interface';
import { ArrowUpOutlined, DeleteOutlined, HistoryOutlined, LoadingOutlined, LogoutOutlined, MenuOutlined, MessageOutlined, PlusOutlined, RightOutlined, UserOutlined } from '@ant-design/icons';
import { ApiError, errorMessage, request, streamReply } from './api';
import AuthDialog from './AuthDialog';
import ProfileDialog from './ProfileDialog';
import UserAvatar from './UserAvatar';
import Markdown from './Markdown';
import AdminWorkspace from './AdminWorkspace';
import type { ChatMessage, ChatState, Conversation, ConversationDetail, ConversationPage, SessionUser } from './types';

function savedConversation(userId: number) {
  try { return sessionStorage.getItem(`herbal:conversation:${userId}`); } catch { return null; }
}

function rememberConversation(userId: number, id: number | null) {
  try { sessionStorage.setItem(`herbal:conversation:${userId}`, id === null ? 'draft' : String(id)); } catch { /* Storage is optional. */ }
}

function isAbort(error: unknown) { return error instanceof DOMException && error.name === 'AbortError'; }

const SIDEBAR_MIN_WIDTH = 218;
const SIDEBAR_DEFAULT_WIDTH = 250;
const SIDEBAR_STORAGE_KEY = 'herbal:sidebar';

function sidebarMaxWidth() {
  return Math.max(SIDEBAR_MIN_WIDTH, Math.min(480, window.innerWidth - 480));
}

function clampSidebarWidth(width: number) {
  return Math.max(SIDEBAR_MIN_WIDTH, Math.min(sidebarMaxWidth(), width));
}

function savedSidebar() {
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

export default function App() {
  const { message: toast, modal } = AntApp.useApp();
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
  const [authOpen, setAuthOpen] = useState(false);
  const [profileOpen, setProfileOpen] = useState(false);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [sidebarSettings, setSidebarSettings] = useState(savedSidebar);
  const [resizingSidebar, setResizingSidebar] = useState(false);
  const sidebarDrag = useRef<{ pointerId: number; startX: number; startWidth: number } | null>(null);
  const senderRef = useRef<SenderRef>(null);
  const composerRef = useRef<HTMLDivElement>(null);
  const composerStartBounds = useRef<DOMRect | null>(null);
  const composerAnimation = useRef<Animation | null>(null);
  const sendLock = useRef(false);
  const skipLoad = useRef<number | null>(null);
  const generatedTitles = useRef(new Map<number, string>());
  const busy = initializing || workspaceLoading || loadingConversation || sending;

  useEffect(() => {
    try { localStorage.setItem(SIDEBAR_STORAGE_KEY, JSON.stringify(sidebarSettings)); } catch { /* Storage is optional. */ }
  }, [sidebarSettings]);

  useEffect(() => {
    const resize = () => {
      composerAnimation.current?.cancel();
      setSidebarSettings(current => ({ ...current, width: clampSidebarWidth(current.width) }));
      sidebarDrag.current = null;
      setResizingSidebar(false);
    };
    window.addEventListener('resize', resize);
    return () => window.removeEventListener('resize', resize);
  }, []);

  useEffect(() => {
    if (!resizingSidebar) return;
    document.body.classList.add('resizing-sidebar');
    return () => document.body.classList.remove('resizing-sidebar');
  }, [resizingSidebar]);

  function finishSidebarResize() {
    sidebarDrag.current = null;
    setResizingSidebar(false);
  }

  function toggleSidebar() {
    finishSidebarResize();
    setSidebarSettings(current => ({ ...current, collapsed: !current.collapsed }));
  }

  function clearWorkspace() {
    setProfileOpen(false);
    generatedTitles.current.clear();
    setConversations([]);
    setNextCursor(null);
    setHasMore(false);
    setActiveId(null);
    setMessages([]);
    setConfiguration(null);
  }

  function reportError(reason: unknown) {
    if (isAbort(reason)) return;
    setNotice(errorMessage(reason));
    if (reason instanceof ApiError && reason.status === 401) {
      setUser(null);
      clearWorkspace();
      setAuthOpen(true);
    }
  }

  async function loadWorkspace(account: SessionUser, signal?: AbortSignal) {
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
      const saved = savedConversation(account.id);
      setActiveId(saved === 'draft' ? null : page.items.find(item => String(item.id) === saved)?.id ?? page.items[0]?.id ?? null);
    } finally {
      if (!signal?.aborted) setWorkspaceLoading(false);
    }
  }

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
  }, []);

  useEffect(() => {
    if (activeId === null || !user) {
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
  }, [activeId, user?.id]);

  function withGeneratedTitles(list: Conversation[]) {
    // 较早发出的列表请求不能用旧标题覆盖刚收到的推送。
    return list.map(item => {
      const title = generatedTitles.current.get(item.id);
      return title === undefined ? item : { ...item, title };
    });
  }

  /** 用最新的第一页刷新已加载的会话：新会话置顶、标题就地更新，已加载的更早分页保留。 */
  function mergeFirstConversationPage(page: ConversationPage) {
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
  }

  async function refreshConversations() {
    mergeFirstConversationPage(await request<ConversationPage>('/api/chat/conversations'));
  }

  async function loadMoreConversations() {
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
  }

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
    if (user) rememberConversation(user.id, null);
    senderRef.current?.focus();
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
    let succeeded = false;
    try {
      let id = activeId;
      if (id === null) {
        const created = await request<Conversation>('/api/chat/conversations', { method: 'POST' });
        id = created.id;
        skipLoad.current = id;
        setConversations(list => [created, ...list]);
        setActiveId(id);
        rememberConversation(user.id, id);
      }
      if (messages.length === 0) composerStartBounds.current = composerRef.current?.getBoundingClientRect() ?? null;
      setMessages(list => [...list, { id: questionId, role: 'user', content: question }, { id: pendingId, role: 'assistant', content: '', state: 'pending' }]);
      const reply = await streamReply(id, question, delta => {
        setMessages(list => list.map(item => item.id === pendingId
          ? { ...item, content: item.content + delta, state: undefined } : item));
      });
      setMessages(list => list.map(item => item.id === pendingId
        ? { ...item, content: reply, state: undefined } : item));
      succeeded = true;
    } catch (reason) {
      setMessages(list => list.filter(item => item.id !== questionId && item.id !== pendingId));
      setDraft(current => current || question);
      reportError(reason);
    } finally {
      sendLock.current = false;
      setSending(false);
    }
    if (succeeded) {
      try { await refreshConversations(); } catch (reason) { reportError(reason); }
      senderRef.current?.focus();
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
            const next = remaining[0]?.id ?? null;
            setActiveId(next);
            if (user) rememberConversation(user.id, next);
          }
          void toast.success('对话已删除');
        } catch (reason) {
          reportError(reason);
          throw reason;
        }
      },
    });
  }

  async function logout() {
    try {
      await request('/api/auth/logout', { method: 'POST' });
      setUser(null);
      clearWorkspace();
      setDraft('');
      setNotice('');
      void toast.success('已退出登录');
    } catch (reason) { reportError(reason); }
  }

  async function loggedIn(account: SessionUser) {
    setAuthOpen(false);
    setUser(account);
    setNotice('');
    clearWorkspace();
    try { await loadWorkspace(account); } catch (reason) { reportError(reason); }
  }

  const bubbleRole: BubbleListProps['role'] = useMemo(() => ({
    user: {
      placement: 'end', variant: 'filled', shape: 'corner',
      avatar: <UserAvatar url={user?.avatarUrl} size={32} />,
      contentRender: (content: string) => <div className="user-message">{content}</div>,
      classNames: { root: 'user-bubble' },
    },
    ai: {
      placement: 'start', variant: 'outlined', shape: 'corner',
      avatar: <Avatar size={32} src="/icon.svg" alt="本草AI" />,
      contentRender: (content: string) => <Markdown content={content} />,
      classNames: { root: 'assistant-bubble' },
    },
  }), [user?.avatarUrl]);

  const emptyChat = !initializing && !workspaceLoading && !loadingConversation && messages.length === 0;
  useLayoutEffect(() => {
    const before = composerStartBounds.current;
    composerStartBounds.current = null;
    const composer = composerRef.current;
    if (emptyChat || !before || !composer || window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;
    const after = composer.getBoundingClientRect();
    if (!after.width || !after.height) return;
    // Start at the previous on-screen position, then settle into the bottom layout.
    const movement = composer.animate([
      { transform: `translate(${before.left - after.left}px, ${before.top - after.top}px) scale(${before.width / after.width}, ${before.height / after.height})` },
      { transform: 'translate(0, 0) scale(1, 1)' },
    ], { duration: 480, easing: 'cubic-bezier(.22, 1, .36, 1)' });
    composerAnimation.current = movement;
    const messagesAnimation = composer.parentElement?.querySelector('.message-list')?.animate([
      { opacity: 0, transform: 'translateY(10px)' },
      { opacity: 1, transform: 'translateY(0)' },
    ], { duration: 320, delay: 100, fill: 'backwards', easing: 'ease-out' });
    return () => {
      movement.cancel();
      messagesAnimation?.cancel();
      if (composerAnimation.current === movement) composerAnimation.current = null;
    };
  }, [emptyChat]);
  const activeTitle = conversations.find(item => item.id === activeId)?.title || '新对话';
  const brand = <a className="brand" href="/" aria-label="本草 AI 首页"><img src="/icon.svg" alt="" width={35} height={35} /><span>本草 AI</span></a>;

  const sidebar = <div className="sidebar-inner">
    <div className="sidebar-brand">
      {brand}
      <Tooltip title="收起对话列表">
        <Button className="sidebar-toggle" type="text" icon={<img src="/icons/sidebar-toggle.svg" width={24} height={24} alt="" />} aria-label="收起对话列表" aria-expanded aria-controls="conversation-sidebar" onClick={toggleSidebar} />
      </Tooltip>
    </div>
    <Button className="new-chat" icon={<PlusOutlined />} onClick={startNewChat} disabled={busy || (!!user && user.role !== 0)}>开始新对话</Button>
    <div className="history-heading"><HistoryOutlined /><span>{initializing || workspaceLoading || conversations.length > 0 ? '最近对话' : '暂无对话'}</span></div>
    <div className="history-list" onScroll={onHistoryScroll}>
      {workspaceLoading ? <Skeleton active paragraph={{ rows: 4 }} title={false} /> : conversations.length ? <Conversations
        activeKey={activeId === null ? undefined : String(activeId)}
        items={conversations.map(item => ({ key: String(item.id), label: item.title, icon: <MessageOutlined />, disabled: busy }))}
        onActiveChange={key => {
          if (busy) return;
          const id = Number(key);
          setActiveId(id); setNotice(''); setDrawerOpen(false);
          if (user) rememberConversation(user.id, id);
        }}
        menu={item => ({ items: [{ key: 'delete', label: '删除对话', danger: true, icon: <DeleteOutlined />, disabled: busy }], onClick: () => deleteConversation(Number(item.key)) })}
      /> : user ? <div className="history-empty"><MessageOutlined /><p>还没有对话记录</p><span>从一个问题开始吧。</span></div> : null}
      {!workspaceLoading && conversations.length > 0 && (hasMore || loadingMore) && <div className="history-pagination" aria-live="polite">
        {loadingMore ? <Spin size="small" /> : <Button type="text" size="small" onClick={() => void loadMoreConversations()}>加载更多对话</Button>}
      </div>}
    </div>
    <div className="sidebar-account">{user ? <Dropdown trigger={['click']} menu={{ items: [{ key: 'profile', label: '个人信息', icon: <UserOutlined />, disabled: busy }, { key: 'logout', label: '退出登录', icon: <LogoutOutlined />, disabled: busy }], onClick: ({ key }) => { if (key === 'profile') { setDrawerOpen(false); setProfileOpen(true); } else if (key === 'logout') void logout(); } }}><Button type="text" className="account-button" disabled={busy}><UserAvatar url={user.avatarUrl} size={28} /><span>{user.username}</span><RightOutlined /></Button></Dropdown> : <Button block onClick={() => setAuthOpen(true)} disabled={initializing}>登录 / 注册</Button>}</div>
  </div>;

  return <div className="app-shell">
    <aside id="conversation-sidebar" className={`sidebar${sidebarSettings.collapsed ? ' is-collapsed' : ''}${resizingSidebar ? ' is-resizing' : ''}`} inert={sidebarSettings.collapsed} aria-hidden={sidebarSettings.collapsed} style={{ width: sidebarSettings.collapsed ? 0 : sidebarSettings.width, '--sidebar-width': `${sidebarSettings.width}px` } as CSSProperties}>
      {sidebar}
      <div
        className={`sidebar-resizer${resizingSidebar ? ' is-resizing' : ''}`}
        role="separator"
        aria-label="调整对话列表宽度"
        aria-controls="conversation-sidebar"
        aria-orientation="vertical"
        aria-valuemin={SIDEBAR_MIN_WIDTH}
        aria-valuemax={sidebarMaxWidth()}
        aria-valuenow={Math.round(sidebarSettings.width)}
        aria-valuetext={`${Math.round(sidebarSettings.width)} 像素`}
        tabIndex={0}
        title="拖动调整宽度，双击恢复默认宽度"
        onPointerDown={event => {
          if (event.button !== 0 || !event.isPrimary) return;
          event.preventDefault();
          event.currentTarget.setPointerCapture(event.pointerId);
          sidebarDrag.current = { pointerId: event.pointerId, startX: event.clientX, startWidth: sidebarSettings.width };
          setResizingSidebar(true);
        }}
        onPointerMove={event => {
          const drag = sidebarDrag.current;
          if (!drag || drag.pointerId !== event.pointerId) return;
          setSidebarSettings(current => ({ ...current, width: clampSidebarWidth(drag.startWidth + event.clientX - drag.startX) }));
        }}
        onPointerUp={event => {
          finishSidebarResize();
          if (event.currentTarget.hasPointerCapture(event.pointerId)) event.currentTarget.releasePointerCapture(event.pointerId);
        }}
        onPointerCancel={finishSidebarResize}
        onLostPointerCapture={finishSidebarResize}
        onDoubleClick={() => setSidebarSettings(current => ({ ...current, width: clampSidebarWidth(SIDEBAR_DEFAULT_WIDTH) }))}
        onKeyDown={event => {
          let width: number;
          if (event.key === 'ArrowLeft') width = sidebarSettings.width - 10;
          else if (event.key === 'ArrowRight') width = sidebarSettings.width + 10;
          else if (event.key === 'Home') width = SIDEBAR_MIN_WIDTH;
          else if (event.key === 'End') width = sidebarMaxWidth();
          else return;
          event.preventDefault();
          setSidebarSettings(current => ({ ...current, width: clampSidebarWidth(width) }));
        }}
      />
    </aside>
    <Drawer open={drawerOpen} onClose={() => setDrawerOpen(false)} placement="left" width={280} title="对话记录" styles={{ body: { padding: 0 } }} className="mobile-sidebar">{sidebar}</Drawer>
    <main className="main-panel">
      <header className="topbar"><div className="topbar-location">
        {sidebarSettings.collapsed && <Tooltip title="展开对话列表">
          <Button className="sidebar-toggle" type="text" icon={<img src="/icons/sidebar-toggle.svg" width={24} height={24} alt="" />} aria-label="展开对话列表" aria-expanded={false} aria-controls="conversation-sidebar" onClick={toggleSidebar} />
        </Tooltip>}
        <Button className="mobile-menu" type="text" icon={<MenuOutlined />} aria-label="打开对话列表" onClick={() => setDrawerOpen(true)} /><img className="mobile-brand" src="/icon.svg" alt="" /><span className="conversation-title" title={activeTitle}>{activeTitle}</span></div></header>
      {user && user.role !== 0 ? <section className="conversation"><AdminWorkspace user={user} /></section> : <div className={`chat-workspace${emptyChat ? ' is-empty' : ''}`}><section className={`conversation ${messages.length ? 'has-messages' : ''}`} aria-label="对话内容">
        {initializing || workspaceLoading || loadingConversation ? <div className="conversation-loading"><Spin /><p>正在准备你的问答空间…</p></div> : messages.length ? <Bubble.List
          className="message-list"
          autoScroll
          role={bubbleRole}
          items={messages.map((item, index) => ({
            key: item.id,
            role: item.role === 'user' ? 'user' : 'ai',
            content: item.content,
            loading: item.state === 'pending',
            streaming: sending && item.role === 'assistant' && index === messages.length - 1,
          }))}
        /> : <div className="welcome-screen">
          <Welcome className="welcome-card" variant="borderless" icon={<img src="/icon.svg" width={68} height={68} alt="" />} title="你好，我是本草AI" />
        </div>}
      </section>
      <div className="composer-area" ref={composerRef}>
        {notice && <Alert className="chat-notice" type="warning" showIcon title={notice} closable onClose={() => setNotice('')} />}
        {!notice && configuration && !configuration.configured && <Alert className="chat-notice" type="info" showIcon title="模型尚未配置，请在服务端配置 API Key 后重启服务。" />}
        <Sender
          ref={senderRef}
          className="chat-sender"
          value={draft}
          onChange={setDraft}
          onSubmit={value => void submit(value)}
          placeholder="向本草AI提问"
          submitType="enter"
          autoSize={{ minRows: 1, maxRows: 5 }}
          disabled={initializing || workspaceLoading || loadingConversation}
          readOnly={sending}
          loading={sending}
          suffix={(_, { components: { SendButton } }) => sending ? <span className="sending-indicator" role="status" aria-label="正在生成回答"><LoadingOutlined /></span> : <Tooltip title={!user ? '登录后发送' : '发送问题'}><SendButton icon={<ArrowUpOutlined />} disabled={!draft.trim() || draft.length > 4000 || busy} /></Tooltip>}
        />
        <div className="composer-footer"><span>Enter 发送<span className="footer-dot">·</span>Shift + Enter 换行{draft.length > 3500 && <span className={draft.length > 4000 ? 'limit-exceeded' : ''}> · {draft.length}/4000</span>}</span>{configuration?.model && <span>{configuration.model}</span>}</div>
      </div>
      </div>}
    </main>
    <AuthDialog open={authOpen} onClose={() => setAuthOpen(false)} onSuccess={account => void loggedIn(account)} />
    {user && <ProfileDialog open={profileOpen} user={user} onClose={() => setProfileOpen(false)} onSuccess={account => { setUser(account); setProfileOpen(false); void toast.success('个人信息已更新'); }} onAvatarChange={account => { setUser(account); void toast.success('头像已更新'); }} onSessionExpired={reason => { setProfileOpen(false); reportError(reason); }} />}
  </div>;
}
