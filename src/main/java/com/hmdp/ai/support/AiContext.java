package com.hmdp.ai.support;

/**
 * AI 请求上下文（ThreadLocal）。
 * <p>
 * 保存本次请求的登录用户 id（工具里模拟登录态用），以及「本次回答是否调用过业务工具」标记
 * （调用过工具的回答结果可能随库存/数据变化，不写入回答缓存）。
 */
public final class AiContext {

    private static final ThreadLocal<Long> USER_ID = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> TOOL_INVOKED = new ThreadLocal<>();

    private AiContext() {
    }

    public static void init(Long userId) {
        USER_ID.set(userId);
        TOOL_INVOKED.set(false);
    }

    public static Long getUserId() {
        return USER_ID.get();
    }

    public static void markToolInvoked() {
        TOOL_INVOKED.set(true);
    }

    public static boolean isToolInvoked() {
        return Boolean.TRUE.equals(TOOL_INVOKED.get());
    }

    public static void clear() {
        USER_ID.remove();
        TOOL_INVOKED.remove();
    }
}
