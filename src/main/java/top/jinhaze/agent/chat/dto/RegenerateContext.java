package top.jinhaze.agent.chat.dto;

import java.util.List;

public record RegenerateContext(List<Message> input, int replaceFromSeq, int expectedMaxSeq) {}
