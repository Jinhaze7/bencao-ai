package top.jinhaze.agent.chat.dto;

public record StreamError(int status, String message, String traceId) {}
