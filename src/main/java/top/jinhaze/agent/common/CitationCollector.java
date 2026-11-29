package top.jinhaze.agent.common;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 单次问答请求内的引用来源收集器。
 *
 * 使用 ThreadLocal 让 RAG 检索与联网搜索在生成链路中按出现顺序登记来源，
 * 并返回统一的从 1 开始的编号；调用方在回答结束后读取快照并随回答一起保存。
 */
@Component
public class CitationCollector {
    private static final ThreadLocal<List<Citation>> HOLDER = new ThreadLocal<>();

    /** 在当前线程开启一次收集；重复调用会覆盖旧集合。 */
    public void begin() {
        HOLDER.set(new ArrayList<>());
    }

    /**
     * 登记一条来源并返回其全局编号（从 1 开始）。
     * 若当前线程不在收集上下文中（例如联网工具在流式调用中被调度到其他线程执行），
     * 返回 -1，调用方需退化为本地编号，且本次结果不会被收集。
     */
    public int add(Citation citation) {
        List<Citation> list = HOLDER.get();
        if (list == null) {
            return -1;
        }
        list.add(citation);
        return list.size();
    }

    /** 返回当前线程已收集来源的不可变快照；未开启时返回空列表。 */
    public List<Citation> snapshot() {
        List<Citation> list = HOLDER.get();
        return list == null ? List.of() : List.copyOf(list);
    }

    /** 结束收集并清理当前线程的上下文。 */
    public void end() {
        HOLDER.remove();
    }
}