package top.jinhaze.agent.chat.dto;

import java.util.List;

public record ConversationPage(List<Conversation> items, String nextCursor, boolean hasMore) {}
