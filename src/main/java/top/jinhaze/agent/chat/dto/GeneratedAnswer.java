package top.jinhaze.agent.chat.dto;

import java.util.List;
import top.jinhaze.agent.common.Citation;

public record GeneratedAnswer(String reply, List<Citation> citations) {}
