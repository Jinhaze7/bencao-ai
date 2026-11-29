import { Alert, Button, Segmented, Tooltip } from 'antd';
import { Sender } from '@ant-design/x';
import type { SenderRef } from '@ant-design/x/es/sender/interface';
import { ArrowUpOutlined, StopOutlined } from '@ant-design/icons';
import type { RefObject } from 'react';
import type { ChatState, SessionUser, WebSearchMode } from '../../types';

export default function Composer({ composerRef, senderRef, notice, configuration, draft, disabled, sending, user, busy, webSearch, webSearchConfigured, onDraftChange, onSubmit, onWebSearchChange, onStop, onNoticeClose }: {
  composerRef: RefObject<HTMLDivElement | null>;
  senderRef: RefObject<SenderRef | null>;
  notice: string;
  configuration: ChatState | null;
  draft: string;
  disabled: boolean;
  sending: boolean;
  user: SessionUser | null;
  busy: boolean;
  webSearch: WebSearchMode;
  webSearchConfigured: boolean;
  onDraftChange: (value: string) => void;
  onSubmit: (value: string) => void;
  onWebSearchChange: (mode: WebSearchMode) => void;
  onStop: () => void;
  onNoticeClose: () => void;
}) {
  const footer = <div className="composer-footer">
    <span>Enter 发送<span className="footer-dot">·</span>Shift + Enter 换行{draft.length > 3500 && <span className={draft.length > 4000 ? 'limit-exceeded' : ''}> · {draft.length}/4000</span>}</span>
    <div className="composer-tools">
      {webSearchConfigured && (
        <Segmented
          className="search-mode"
          size="small"
          value={webSearch}
          onChange={value => onWebSearchChange(value as WebSearchMode)}
          options={[
            { label: '自动', value: 'AUTO' },
            { label: '强制搜索', value: 'ON' },
            { label: '关闭', value: 'OFF' },
          ]}
        />
      )}
      {configuration?.model && <span className="model-name">{configuration.model}</span>}
    </div>
  </div>;

  return <div className="composer-area" ref={composerRef}>
    {notice && <Alert className="chat-notice" type="warning" showIcon title={notice} closable onClose={onNoticeClose} />}
    {!notice && configuration && !configuration.configured && <Alert className="chat-notice" type="info" showIcon title="模型尚未配置，请在服务端配置 API Key 后重启服务。" />}
    <Sender
      ref={senderRef}
      className="chat-sender"
      value={draft}
      onChange={onDraftChange}
      onSubmit={value => void onSubmit(value)}
      placeholder="向本草AI提问"
      submitType="enter"
      autoSize={{ minRows: 1, maxRows: 5 }}
      disabled={disabled}
      readOnly={sending}
      suffix={(_, { components: { SendButton } }) => sending
        ? <Button className="stop-button" size="small" icon={<StopOutlined />} onClick={onStop}>停止</Button>
        : <Tooltip title={!user ? '登录后发送' : '发送问题'}><SendButton icon={<ArrowUpOutlined />} disabled={!draft.trim() || draft.length > 4000 || busy} /></Tooltip>}
      footer={footer}
    />
  </div>;
}
