package top.jinhaze.agent.chat.dto;

public record FirstTurnSaved(long conversationId, long userId, String question, String fallbackTitle) {}
