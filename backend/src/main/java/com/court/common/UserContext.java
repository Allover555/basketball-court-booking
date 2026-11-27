package com.court.common;

/** 保存当前请求的登录用户信息 */
public final class UserContext {
    private static final ThreadLocal<Long> USER_ID = new ThreadLocal<>();
    private static final ThreadLocal<String> ROLE = new ThreadLocal<>();

    private UserContext() {}

    public static void set(Long userId, String role) {
        USER_ID.set(userId);
        ROLE.set(role);
    }

    /** 必须登录，否则抛 401 */
    public static Long userId() {
        Long id = USER_ID.get();
        if (id == null) throw new BizException(401, "请先登录");
        return id;
    }

    /** 公开接口使用：未登录返回 null */
    public static Long userIdOrNull() {
        return USER_ID.get();
    }

    public static boolean isAdmin() {
        return "ADMIN".equals(ROLE.get());
    }

    public static void clear() {
        USER_ID.remove();
        ROLE.remove();
    }
}
