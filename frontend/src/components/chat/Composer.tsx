import { Alert, Button, Dropdown, Tooltip } from 'antd';
import { Sender } from '@ant-design/x';
import type { SenderRef } from '@ant-design/x/es/sender/interface';
import { ArrowUpOutlined, DownOutlined, GlobalOutlined, StopOutlined } from '@ant-design/icons';
import type { RefObject } from 'react';
import type { ChatState, SessionUser, WebSearchMode } from '../../types';

const SEARCH_MODES: { key: WebSearchMode; label: string; hint: string }[] = [
  { key: 'AUTO', label: '自动', hint: '由模型判断本轮是否需要联网' },
  { key: 'ON', label: '强制搜索', hint: '本轮先联网搜索，再依据结果回答' },
  { key: 'OFF', label: '关闭', hint: '本轮不联网，仅用知识库与模型已有知识' },
];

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
  const searchMode = SEARCH_MODES.find(mode => mode.key === webSearch) ?? SEARCH_MODES[0];
  const searchTip = !user
    ? '登录后可使用联网搜索'
    : webSearchConfigured
      ? `联网搜索：${searchMode.label} · ${searchMode.hint}`
      : '服务端未配置 TAVILY_API_KEY，联网搜索暂不可用';

  // 输入框内右下角的联网搜索入口：图标 + 当前档位，点击展开三档选项。
  const searchEntry = <Tooltip title={searchTip}>
    <Dropdown
      trigger={['click']}
      disabled={!webSearchConfigured}
      menu={{
        selectable: true,
        selectedKeys: [webSearch],
        items: SEARCH_MODES.map(mode => ({
          key: mode.key,
          label: <span className="web-search-option"><span>{mode.label}</span><small>{mode.hint}</small></span>,
        })),
        onClick: ({ key }) => onWebSearchChange(key as WebSearchMode),
      }}
    >
      <Button
        className={`web-search-entry is-${webSearch.toLowerCase()}${webSearchConfigured ? '' : ' is-unavailable'}`}
        type="text"
        size="small"
        icon={<GlobalOutlined />}
        aria-disabled={!webSearchConfigured}
        aria-label={`联网搜索：${searchMode.label}`}
      >
        <span className="web-search-label">联网搜索 · {searchMode.label}</span>
        <DownOutlined className="web-search-caret" />
      </Button>
    </Dropdown>
  </Tooltip>;

  const footer = <div className="composer-footer">
    <span>Enter 发送<span className="footer-dot">·</span>Shift + Enter 换行{draft.length > 3500 && <span className={draft.length > 4000 ? 'limit-exceeded' : ''}> · {draft.length}/4000</span>}</span>
    <div className="composer-tools">
      {searchEntry}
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
