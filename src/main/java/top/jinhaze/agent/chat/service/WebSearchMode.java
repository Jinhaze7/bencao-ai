package top.jinhaze.agent.chat.service;

/**
 * 用户可选的联网搜索模式。
 * AUTO 由模型自行判断是否需要搜索；ON 强制本轮先搜索；OFF 禁用联网搜索。
 */
public enum WebSearchMode {
    AUTO,
    ON,
    OFF
}
