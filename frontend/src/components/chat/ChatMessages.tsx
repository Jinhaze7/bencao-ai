import { useMemo } from 'react';
import { Avatar, Spin } from 'antd';
import { Bubble, Welcome } from '@ant-design/x';
import type { BubbleListProps } from '@ant-design/x/es/bubble/interface';
import Markdown from '../common/Markdown';
import UserAvatar from '../common/UserAvatar';
import type { ChatMessage, SessionUser } from '../../types';

export default function ChatMessages({ user, initializing, workspaceLoading, loadingConversation, messages, sending }: {
  user: SessionUser | null;
  initializing: boolean;
  workspaceLoading: boolean;
  loadingConversation: boolean;
  messages: ChatMessage[];
  sending: boolean;
}) {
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

  return <section className={`conversation ${messages.length ? 'has-messages' : ''}`} aria-label="对话内容">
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
  </section>;
}
