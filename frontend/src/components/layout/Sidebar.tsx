import { Button, Dropdown, Skeleton, Spin, Tooltip } from 'antd';
import { Conversations } from '@ant-design/x';
import { BgColorsOutlined, CheckOutlined, DeleteOutlined, EditOutlined, HistoryOutlined, KeyOutlined, LogoutOutlined, MessageOutlined, MoonOutlined, PlusCircleOutlined, RightOutlined, SunOutlined, SyncOutlined, UserOutlined } from '@ant-design/icons';
import type { ReactNode, UIEvent } from 'react';
import UserAvatar from '../common/UserAvatar';
import type { ThemeMode } from '../../theme';
import type { Conversation, SessionUser } from '../../types';

const THEME_OPTIONS: { key: ThemeMode; label: string; icon: ReactNode }[] = [
  { key: 'light', label: '浅色模式', icon: <SunOutlined /> },
  { key: 'dark', label: '深色模式', icon: <MoonOutlined /> },
  { key: 'system', label: '跟随系统', icon: <SyncOutlined /> },
];

export default function Sidebar({ user, initializing, workspaceLoading, busy, conversations, activeId, hasMore, loadingMore, themeMode, onThemeModeChange, onToggleSidebar, onStartNewChat, onHistoryScroll, onLoadMore, onSelect, onDelete, onRename, onProfile, onChangePassword, onLogout, onLogin }: {
  user: SessionUser | null;
  initializing: boolean;
  workspaceLoading: boolean;
  busy: boolean;
  conversations: Conversation[];
  activeId: number | null;
  hasMore: boolean;
  loadingMore: boolean;
  themeMode: ThemeMode;
  onThemeModeChange: (mode: ThemeMode) => void;
  onToggleSidebar: () => void;
  onStartNewChat: () => void;
  onHistoryScroll: (event: UIEvent<HTMLDivElement>) => void;
  onLoadMore: () => void;
  onSelect: (id: number) => void;
  onDelete: (id: number) => void;
  onRename: (id: number) => void;
  onProfile: () => void;
  onChangePassword: () => void;
  onLogout: () => void;
  onLogin: () => void;
}) {
  const accountMenuItems = [
    { key: 'profile', label: '个人信息', icon: <UserOutlined />, disabled: busy },
    { key: 'password', label: '修改密码', icon: <KeyOutlined />, disabled: busy },
    {
      key: 'appearance',
      icon: <BgColorsOutlined />,
      label: '外观模式',
      children: THEME_OPTIONS.map(option => ({
        key: `theme-${option.key}`,
        icon: option.icon,
        label: <span className="theme-option">{option.label}{themeMode === option.key && <CheckOutlined className="theme-option-check" />}</span>,
      })),
    },
    { type: 'divider' as const },
    { key: 'logout', label: '退出登录', icon: <LogoutOutlined />, disabled: busy },
  ];

  return <div className="sidebar-inner">
    <div className="sidebar-brand">
      <a className="brand" href="/" aria-label="本草 AI 首页"><img src="/icon.svg" alt="" width={35} height={35} /><span>本草 AI</span></a>
      <Tooltip title="收起对话列表">
        <Button className="sidebar-toggle" type="text" icon={<img src="/icons/sidebar-toggle.svg" width={24} height={24} alt="" />} aria-label="收起对话列表" aria-expanded aria-controls="conversation-sidebar" onClick={onToggleSidebar} />
      </Tooltip>
    </div>
    <Button className="new-chat" icon={<PlusCircleOutlined />} onClick={onStartNewChat} disabled={busy || (!!user && user.role !== 0)}>开启新对话</Button>
    <div className="history-heading"><HistoryOutlined /><span>{initializing || workspaceLoading || conversations.length > 0 ? '最近对话' : '暂无对话'}</span></div>
    <div className="history-list" onScroll={onHistoryScroll}>
      {initializing || workspaceLoading ? <Skeleton active paragraph={{ rows: 4 }} title={false} /> : conversations.length ? <Conversations
        activeKey={activeId === null ? undefined : String(activeId)}
        items={conversations.map(item => ({ key: String(item.id), label: item.title, icon: <MessageOutlined />, disabled: busy }))}
        onActiveChange={key => {
          if (busy) return;
          onSelect(Number(key));
        }}
        menu={item => ({ items: [
          { key: 'rename', label: '重命名对话', icon: <EditOutlined />, disabled: busy },
          { key: 'delete', label: '删除对话', danger: true, icon: <DeleteOutlined />, disabled: busy },
        ], onClick: ({ key }) => {
          if (key === 'rename') onRename(Number(item.key));
          else if (key === 'delete') onDelete(Number(item.key));
        } })}
      /> : user ? <div className="history-empty"><MessageOutlined /><p>还没有对话记录</p><span>从一个问题开始吧。</span></div> : null}
      {!workspaceLoading && conversations.length > 0 && (hasMore || loadingMore) && <div className="history-pagination" aria-live="polite">
        {loadingMore ? <Spin size="small" /> : <Button type="text" size="small" onClick={onLoadMore}>加载更多对话</Button>}
      </div>}
    </div>
    <div className="sidebar-account">{user ? <Dropdown trigger={['click']} menu={{ items: accountMenuItems, onClick: ({ key }) => {
      if (key === 'profile') onProfile();
      else if (key === 'password') onChangePassword();
      else if (key === 'logout') onLogout();
      else if (key.startsWith('theme-')) onThemeModeChange(key.slice('theme-'.length) as ThemeMode);
    } }}><Button type="text" className="account-button" disabled={busy}><UserAvatar url={user.avatarUrl} size={28} /><span>{user.username}</span><RightOutlined /></Button></Dropdown> : <Button block onClick={onLogin} disabled={initializing}>登录 / 注册</Button>}</div>
  </div>;
}
