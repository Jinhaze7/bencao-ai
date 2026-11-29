package top.jinhaze.agent.chat.dto;

import java.time.LocalDateTime;
import java.util.List;
import top.jinhaze.agent.common.Citation;

public record Message(long id, int seqNo, String role, String content, LocalDateTime createdAt,
        List<Citation> citations) {}
