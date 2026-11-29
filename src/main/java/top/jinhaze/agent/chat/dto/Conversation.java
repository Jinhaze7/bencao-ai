package top.jinhaze.agent.chat.dto;

import java.time.LocalDateTime;

public record Conversation(long id, String title, LocalDateTime createdAt, LocalDateTime updatedAt) {}
