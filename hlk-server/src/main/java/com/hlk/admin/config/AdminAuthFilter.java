package com.hlk.admin.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hlk.admin.service.AdminRolePolicy;
import com.hlk.admin.service.AuthService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 后台鉴权：
 * - 问答页需要的只读接口和 RAG / 会话接口保持公开；
 * - 其余 /api/** 必须带 X-Admin-Token；
 * - 登录后按角色限制后台接口。
 */
@Component
@Order(1)
public class AdminAuthFilter extends OncePerRequestFilter {

    private final AuthService auth;
    private final ObjectMapper mapper;

    public AdminAuthFilter(AuthService auth, ObjectMapper mapper) {
        this.auth = auth;
        this.mapper = mapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI();
        if (!path.startsWith("/api/")) {
            return true;
        }
        if ("/api/auth/login".equals(path)) {
            return true;
        }
        if (path.startsWith("/api/kb/rag/") || path.startsWith("/api/kb/chat/")) {
            return true;
        }
        if ("POST".equalsIgnoreCase(request.getMethod()) && "/api/kb/feedback".equals(path)) {
            return true;
        }
        if ("GET".equalsIgnoreCase(request.getMethod())
                && ("/api/kb/sources".equals(path) || "/api/kb/device-models".equals(path))) {
            return true;
        }
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = request.getHeader("X-Admin-Token");
        Map<String, Object> profile = auth.me(token);
        if (profile == null) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setCharacterEncoding("UTF-8");
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("message", "登录已失效，请重新登录");
            response.getWriter().write(mapper.writeValueAsString(body));
            return;
        }

        String role = profile.get("role") == null ? null : String.valueOf(profile.get("role"));
        if (!AdminRolePolicy.isAllowed(role, request.getMethod(), request.getRequestURI())) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setCharacterEncoding("UTF-8");
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("message", "当前角色（" + AdminRolePolicy.label(role) + "）无权执行该操作");
            response.getWriter().write(mapper.writeValueAsString(body));
            return;
        }
        filterChain.doFilter(request, response);
    }
}
