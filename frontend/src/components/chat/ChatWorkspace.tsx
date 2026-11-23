import { forwardRef, useEffect, useImperativeHandle, useLayoutEffect, useRef } from 'react';
import type { RefObject } from 'react';
import type { SenderRef } from '@ant-design/x/es/sender/interface';
import ChatMessages from './ChatMessages';
import Composer from './Composer';
import type { ChatMessage, ChatState, SessionUser } from '../../types';

export interface ChatWorkspaceHandle { captureStartBounds: () => void; }

const ChatWorkspace = forwardRef<ChatWorkspaceHandle, {
  user: SessionUser | null;
  initializing: boolean;
  workspaceLoading: boolean;
  loadingConversation: boolean;
  messages: ChatMessage[];
  sending: boolean;
  notice: string;
  configuration: ChatState | null;
  draft: string;
  busy: boolean;
  senderRef: RefObject<SenderRef | null>;
  onDraftChange: (value: string) => void;
  onSubmit: (value: string) => void;
  onNoticeClose: () => void;
}>(function ChatWorkspace({ user, initializing, workspaceLoading, loadingConversation, messages, sending, notice, configuration, draft, busy, senderRef, onDraftChange, onSubmit, onNoticeClose }, ref) {
  const composerRef = useRef<HTMLDivElement>(null);
  const composerStartBounds = useRef<DOMRect | null>(null);
  const composerAnimation = useRef<Animation | null>(null);
  const emptyChat = !initializing && !workspaceLoading && !loadingConversation && messages.length === 0;

  useImperativeHandle(ref, () => ({
    captureStartBounds: () => { composerStartBounds.current = composerRef.current?.getBoundingClientRect() ?? null; },
  }), []);

  useEffect(() => {
    const cancel = () => composerAnimation.current?.cancel();
    window.addEventListener('resize', cancel);
    return () => window.removeEventListener('resize', cancel);
  }, []);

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

  return <div className={`chat-workspace${emptyChat ? ' is-empty' : ''}`}>
    <ChatMessages user={user} initializing={initializing} workspaceLoading={workspaceLoading} loadingConversation={loadingConversation} messages={messages} sending={sending} />
    <Composer composerRef={composerRef} senderRef={senderRef} notice={notice} configuration={configuration} draft={draft} disabled={initializing || workspaceLoading || loadingConversation} sending={sending} user={user} busy={busy} onDraftChange={onDraftChange} onSubmit={onSubmit} onNoticeClose={onNoticeClose} />
  </div>;
});

export default ChatWorkspace;
