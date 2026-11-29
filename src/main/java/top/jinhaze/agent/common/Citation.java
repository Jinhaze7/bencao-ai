package top.jinhaze.agent.common;

/**
 * 回答中可展示的一条引用来源：知识库召回片段或联网搜索结果。
 * 前端按列表顺序渲染编号（从 1 开始），后端注入提示词时使用相同编号。
 */
public record Citation(String type, String title, String url, String snippet) {
    public static final String TYPE_KNOWLEDGE = "knowledge";
    public static final String TYPE_WEB = "web";
}