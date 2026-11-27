package com.court.config;

import com.court.common.Result;
import com.court.common.UserContext;
import com.court.entity.User;
import com.court.mapper.UserMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import org.springframework.web.method.HandlerMethod;
import com.court.controller.*;

/**
 * 登录校验。
 * 公开接口：带了有效 token 就识别用户（如日历里标出“我的预约”），没带也放行；
 * 其它接口必须登录；/api/admin/** 还要求管理员角色；被禁用的账号立即失效。
 */
@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {


    private final JwtUtil jwtUtil;
    private final UserMapper userMapper;
    private final ObjectMapper objectMapper;

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse resp, Object handler) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(req.getMethod())) return true;
        Class<?> controller = handler instanceof HandlerMethod method ? method.getBeanType() : null;
        boolean isPublic = controller == PublicController.class || controller == AuthController.class;

        String header = req.getHeader("Authorization");
        String token = header != null && header.startsWith("Bearer ") ? header.substring(7).trim() : null;
        User user = null;
        String reason = "请先登录";
        if (token != null && !token.isEmpty()) {
            try {
                Long userId = Long.valueOf(jwtUtil.parse(token).getSubject());
                user = userMapper.selectById(userId);
                if (user == null || user.getStatus() == null || user.getStatus() != 1) {
                    user = null;
                    reason = "账号不存在或已被禁用";
                }
            } catch (JwtException | IllegalArgumentException e) {
                reason = "登录已过期，请重新登录";
            }
        }
        if (user != null) UserContext.set(user.getId(), user.getRole());
        if (isPublic) return true;

        if (user == null) return deny(resp, 401, reason);
        if (controller != null && AdminController.class.isAssignableFrom(controller) && !"ADMIN".equals(user.getRole())) {
            return deny(resp, 403, "无管理员权限");
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest req, HttpServletResponse resp, Object handler, Exception ex) {
        UserContext.clear();
    }

    private boolean deny(HttpServletResponse resp, int code, String msg) throws IOException {
        UserContext.clear();
        resp.setStatus(code);
        resp.setContentType("application/json;charset=UTF-8");
        resp.getWriter().write(objectMapper.writeValueAsString(Result.fail(code, msg)));
        return false;
    }
}
