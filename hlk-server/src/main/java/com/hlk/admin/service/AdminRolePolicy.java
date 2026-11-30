package com.hlk.admin.service;

import java.util.Set;

/**
 * 后台角色权限规则。
 *
 * 超级管理员：全部后台接口。
 * 知识库管理员：知识库、统计、基础设施、报表、检索测试；不能碰系统账号/参数/日志。
 * 只读用户：只读查询和检索测试；不能新增、修改、删除、同步、上传。
 *
 * 问答页公开接口在 AdminAuthFilter 里已经直接放行，不经过这里。
 */
public final class AdminRolePolicy {

    public static final String SUPER_ADMIN = "超级管理员";
    public static final String KB_ADMIN = "知识库管理员";
    public static final String READONLY = "只读用户";

    private static final Set<String> READONLY_GET_PREFIXES = Set.of(
            "/api/kb/documents",
            "/api/kb/sources",
            "/api/kb/tags",
            "/api/kb/device-models",
            "/api/kb/stats",
            "/api/kb/infra",
            "/api/kb/report",
            "/api/kb/graph"
    );

    private AdminRolePolicy() {
    }

    public static boolean isAllowed(String role, String method, String path) {
        if (role == null || path == null) {
            return false;
        }
        String verb = method == null ? "GET" : method.toUpperCase();
        if (SUPER_ADMIN.equals(role)) {
            return true;
        }
        if ("/api/auth/".equals(path) || path.startsWith("/api/auth/")) {
            return true;
        }
        if (KB_ADMIN.equals(role)) {
            // 知识库管理员可以管理知识库本身，但系统管理只留给超级管理员。
            return path.startsWith("/api/kb/") && !path.startsWith("/api/kb/system/");
        }
        if (READONLY.equals(role)) {
            if ("POST".equals(verb) && "/api/kb/test/retrieve".equals(path)) {
                return true;
            }
            if (!"GET".equals(verb)) {
                return false;
            }
            for (String prefix : READONLY_GET_PREFIXES) {
                if (path.equals(prefix) || path.startsWith(prefix + "/")) {
                    return true;
                }
            }
            return false;
        }
        return false;
    }

    public static String label(String role) {
        if (SUPER_ADMIN.equals(role)) return "超级管理员";
        if (KB_ADMIN.equals(role)) return "知识库管理员";
        if (READONLY.equals(role)) return "只读用户";
        return role == null ? "未分配角色" : role;
    }
}
