package top.jinhaze.agent.chat.dto;

import java.util.List;

public record Context(List<Message> messages, int lastSeq) {}
