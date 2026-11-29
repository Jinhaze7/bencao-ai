export type AdminSection = 'knowledge' | 'users';

export type WebSearchMode = 'AUTO' | 'ON' | 'OFF';

export interface Citation {
  type: 'knowledge' | 'web';
  title: string;
  url: string | null;
  snippet: string;
}

export interface SessionUser {
  id: number;
  username: string;
  email: string;
  role: 0 | 1 | 2;
  avatarUrl: string | null;
}

export interface AdminUser {
  id: number;
  username: string;
  email: string;
  role: 0 | 1 | 2;
  status: 0 | 1;
  avatarUrl: string | null;
}

export interface ChatState {
  model: string;
  configured: boolean;
  webSearchConfigured: boolean;
}

export interface Conversation {
  id: number;
  title: string;
  createdAt: string;
  updatedAt: string;
}

export interface ConversationPage {
  items: Conversation[];
  nextCursor: string | null;
  hasMore: boolean;
}

export interface ChatMessage {
  id: number | string;
  role: 'user' | 'assistant';
  content: string;
  state?: 'pending';
  citations?: Citation[];
}

export interface ConversationDetail {
  conversation: Conversation;
  messages: ChatMessage[];
}

export interface UploadedImage {
  url: string;
  name: string;
  size: number;
  contentType: string;
}
