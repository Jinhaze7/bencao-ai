package top.jinhaze.agent.chat.dto;

import java.util.List;

public record ConversationDetail(Conversation conversation, List<Message> messages) {}
