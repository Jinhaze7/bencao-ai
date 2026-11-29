import { useMemo } from 'react';
import { Avatar, Button } from 'antd';
import { Bubble, Welcome } from '@ant-design/x';
import { CopyOutlined, ReloadOutlined } from '@ant-design/icons';
import type { BubbleListProps } from '@ant-design/x/es/bubble/interface';
import Markdown from '../common/Markdown';
import UserAvatar from '../common/UserAvatar';
import type { ChatMessage, SessionUser } from '../../types';

export default function ChatMessages({ user, messages, sending, onCopy, onRegenerate }: {
  user: SessionUser | null;
  messages: ChatMessage[];
  sending: boolean;
  onCopy: (content: string) => void;
  onRegenerate: () => void;
}) {
  const lastAssistantIndex = useMemo(() => {
    for (let i = messages.length - 1; i >= 0; i--) {
      if (messages[i].role === 'assistant') return i;
    }
    return -1;
  }, [messages]);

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
    {messages.length ? <Bubble.List
      className="message-list"
      autoScroll
      role={bubbleRole}
      items={messages.map((item, index) => {
        const isLastAssistant = index === lastAssistantIndex;
        const isStreamingItem = sending && isLastAssistant;
        const showActions = item.role === 'assistant' && item.state !== 'pending' && !isStreamingItem;
        const showRegenerate = showActions && isLastAssistant;
        return {
          key: item.id,
          role: item.role === 'user' ? 'user' : 'ai',
          content: item.content,
          loading: item.state === 'pending',
          streaming: sending && item.role === 'assistant' && isLastAssistant,
          footer: showActions ? (
            <div className="assistant-footer">
              {item.citations && item.citations.length > 0 && (
                <div className="citation-list">
                  {item.citations.map((citation, idx) => (
                    <div className="citation-card" key={`${item.id}-citation-${idx}`}>
                      <span className="citation-index">{idx + 1}</span>
                      <div className="citation-body">
                        {citation.type === 'web' && citation.url
                          ? <a className="citation-title" href={citation.url} target="_blank" rel="noopener noreferrer">{citation.title}</a>
                          : <span className="citation-title">{citation.title}</span>}
                        {citation.snippet && <p className="citation-snippet">{citation.snippet}</p>}
                      </div>
                    </div>
                  ))}
                </div>
              )}
              <div className="message-actions">
                <Button type="text" size="small" icon={<CopyOutlined />} onClick={() => onCopy(item.content)}>复制</Button>
                {showRegenerate && <Button type="text" size="small" icon={<ReloadOutlined />} onClick={onRegenerate}>重新生成</Button>}
              </div>
            </div>
          ) : undefined,
        };
      })}
    /> : <div className="welcome-screen">
      <Welcome className="welcome-card" variant="borderless" icon={<img src="/icon.svg" width={68} height={68} alt="" />} title="你好，我是本草AI" />
    </div>}
  </section>;
}
