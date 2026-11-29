import { useState } from 'react';
import type { ReactNode } from 'react';
import { Button, Drawer, Dropdown, Menu } from 'antd';
import type { MenuProps } from 'antd';
import { BgColorsOutlined, CheckOutlined, KeyOutlined, LogoutOutlined, MenuOutlined, MoonOutlined, ReadOutlined, RightOutlined, SunOutlined, SyncOutlined, TeamOutlined, UserOutlined } from '@ant-design/icons';
import UserAvatar from '../common/UserAvatar';
import type { ThemeMode } from '../../theme';
import type { AdminSection, SessionUser } from '../../types';
import KnowledgeDocuments from './KnowledgeDocuments';
import UserManagement from './UserManagement';

const THEME_OPTIONS: { key: ThemeMode; label: string; icon: ReactNode }[] = [
  { key: 'light', label: '浅色模式', icon: <SunOutlined /> },
  { key: 'dark', label: '深色模式', icon: <MoonOutlined /> },
  { key: 'system', label: '跟随系统', icon: <SyncOutlined /> },
];

const SECTIONS: Record<AdminSection, { title: string; icon: ReactNode }> = {
  knowledge: { title: '知识库管理', icon: <ReadOutlined /> },
  users: { title: '用户管理', icon: <TeamOutlined /> },
};

export default function AdminLayout({ user, section, themeMode, onThemeModeChange, onNavigate, onProfile, onChangePassword, onLogout }: {
  user: SessionUser;
  section: AdminSection;
  themeMode: ThemeMode;
  onThemeModeChange: (mode: ThemeMode) => void;
  onNavigate: (section: AdminSection) => void;
  onProfile: () => void;
  onChangePassword: () => void;
  onLogout: () => void;
}) {
  const [drawerOpen, setDrawerOpen] = useState(false);

  const accountMenuItems: MenuProps['items'] = [
    { key: 'profile', label: '个人信息', icon: <UserOutlined /> },
    { key: 'password', label: '修改密码', icon: <KeyOutlined /> },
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
    { type: 'divider' },
    { key: 'logout', label: '退出登录', icon: <LogoutOutlined /> },
  ];

  const menuItems: MenuProps['items'] = (Object.keys(SECTIONS) as AdminSection[]).map(key => ({
    key,
    icon: SECTIONS[key].icon,
    label: SECTIONS[key].title,
  }));

  // 管理端导航：结构与聊天端侧栏完全独立，仅复用 UserAvatar 与主题菜单数据。
  const nav = <div className="admin-nav">
    <div className="admin-nav-brand">
      <a className="admin-brand-link" href="/" aria-label="本草 AI 管理后台" onClick={event => { event.preventDefault(); onNavigate('knowledge'); }}>
        <img src="/icon.svg" alt="" width={34} height={34} />
        <span>本草 AI</span>
      </a>
    </div>
    <div className="admin-nav-caption">管理后台</div>
    <Menu className="admin-nav-menu" mode="inline" selectedKeys={[section]} items={menuItems}
      onClick={({ key }) => { onNavigate(key as AdminSection); setDrawerOpen(false); }} />
    <div className="admin-nav-account">
      <Dropdown trigger={['click']} menu={{ items: accountMenuItems, onClick: ({ key }) => {
        if (key === 'profile') onProfile();
        else if (key === 'password') onChangePassword();
        else if (key === 'logout') onLogout();
        else if (key.startsWith('theme-')) onThemeModeChange(key.slice('theme-'.length) as ThemeMode);
      } }}>
        <Button type="text" className="admin-account-button">
          <UserAvatar url={user.avatarUrl} size={28} />
          <span>{user.username}</span>
          <RightOutlined />
        </Button>
      </Dropdown>
    </div>
  </div>;

  return <div className="admin-root">
    <aside className="admin-aside">{nav}</aside>
    <Drawer open={drawerOpen} onClose={() => setDrawerOpen(false)} placement="left" width={264} title="管理菜单"
      styles={{ body: { padding: 0 } }} className="admin-drawer">{nav}</Drawer>
    <div className="admin-main">
      <header className="admin-topbar">
        <div className="admin-topbar-left">
          <Button className="admin-menu-toggle" type="text" icon={<MenuOutlined />} aria-label="打开管理菜单" onClick={() => setDrawerOpen(true)} />
          <span className="admin-topbar-title">{SECTIONS[section].icon}{SECTIONS[section].title}</span>
        </div>
      </header>
      <main className="admin-content">
        <div className="admin-page">
          <header className="admin-page-head">
            <h1>{user.role === 1 ? '超级管理员工作台' : '管理员工作台'}</h1>
            <p>知识问答请使用普通用户账号，管理员可在此维护知识库与用户。</p>
          </header>
          {section === 'knowledge' ? <KnowledgeDocuments /> : <UserManagement user={user} />}
        </div>
      </main>
    </div>
  </div>;
}