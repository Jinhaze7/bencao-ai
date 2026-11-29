package top.jinhaze.agent.common;

/** 文本处理工具：规范化空白并做码点安全截断，统一用于日志摘要与引用摘要。 */
public final class TextUtils {
    private TextUtils() {}

    /** 将空白折叠为单个空格并去掉首尾空白；null 返回空串。 */
    public static String normalizeWhitespace(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").strip();
    }

    /** 折叠空白后按 Unicode 码点截断到 max 个字符，超出追加省略号；null 返回空串。 */
    public static String excerpt(String text, int max) {
        String flat = normalizeWhitespace(text);
        int count = flat.codePointCount(0, flat.length());
        if (count <= max) {
            return flat;
        }
        return flat.substring(0, flat.offsetByCodePoints(0, max)) + "…";
    }
}
