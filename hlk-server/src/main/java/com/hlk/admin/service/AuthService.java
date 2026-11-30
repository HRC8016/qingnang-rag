package com.hlk.admin.service;

import com.hlk.admin.repo.SystemRepository;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 最小可用后台登录：PBKDF2 密码校验 + 内存令牌。
 * 令牌只保存在进程内，重启后需要重新登录；这对本地演示系统已经够用。
 */
@Service
public class AuthService {

    private static final int TOKEN_TTL_HOURS = 12;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final SystemRepository repo;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();

    public AuthService(SystemRepository repo) {
        this.repo = repo;
    }

    public Map<String, Object> login(String username, String password) {
        String account = username == null ? "" : username.trim();
        String pwd = password == null ? "" : password;
        if (account.isEmpty() || pwd.isEmpty()) {
            throw new IllegalArgumentException("账号或密码不能为空");
        }

        Map<String, Object> user = repo.findLoginUser(account);
        if (user == null || !"启用".equals(String.valueOf(user.get("status"))) ||
                !PasswordUtil.verify(pwd, String.valueOf(user.get("passwordHash")))) {
            throw new IllegalArgumentException("账号或密码错误");
        }

        String token = newToken();
        Map<String, Object> profile = profile(user);
        sessions.put(token, new Session(profile, Instant.now().plus(TOKEN_TTL_HOURS, ChronoUnit.HOURS)));
        repo.touchLogin(((Number) user.get("id")).intValue());

        Map<String, Object> result = new LinkedHashMap<>(profile);
        result.put("token", token);
        result.put("expiresIn", TOKEN_TTL_HOURS * 3600);
        return result;
    }

    public Map<String, Object> me(String token) {
        Session session = validSession(token);
        if (session == null) {
            return null;
        }
        // 每次校验都从数据库刷新角色/状态：管理员改了角色或停用账号后立即生效。
        Map<String, Object> user = repo.findLoginUser(String.valueOf(session.profile.get("username")));
        if (user == null || !"启用".equals(String.valueOf(user.get("status"))) ||
                user.get("passwordHash") == null) {
            sessions.remove(token);
            return null;
        }
        Map<String, Object> fresh = profile(user);
        session.profile.clear();
        session.profile.putAll(fresh);
        return new LinkedHashMap<>(fresh);
    }

    public boolean isValid(String token) {
        return validSession(token) != null;
    }

    public void logout(String token) {
        if (token != null) {
            sessions.remove(token);
        }
    }

    /**
     * 修改当前登录账号的密码。
     * 成功后会让该账号所有令牌失效，前端应回到登录页重新登录。
     */
    public Map<String, Object> changePassword(String token, String oldPassword, String newPassword) {
        Session session = validSession(token);
        if (session == null) {
            throw new IllegalArgumentException("登录已失效，请重新登录");
        }
        if (oldPassword == null || oldPassword.isEmpty()) {
            throw new IllegalArgumentException("请输入原密码");
        }
        if (newPassword == null || newPassword.length() < 6 || newPassword.length() > 64) {
            throw new IllegalArgumentException("新密码长度需为 6-64 位");
        }
        if (oldPassword.equals(newPassword)) {
            throw new IllegalArgumentException("新密码不能与原密码相同");
        }

        int id = ((Number) session.profile.get("id")).intValue();
        Map<String, Object> user = repo.findLoginUser(String.valueOf(session.profile.get("username")));
        if (user == null || !PasswordUtil.verify(oldPassword, String.valueOf(user.get("passwordHash")))) {
            throw new IllegalArgumentException("原密码不正确");
        }

        repo.updatePasswordHash(id, PasswordUtil.hash(newPassword));
        // 所有设备上的旧令牌一起失效，避免改密后旧会话还能操作。
        sessions.entrySet().removeIf(e -> {
            Object sid = e.getValue().profile.get("id");
            return sid instanceof Number && ((Number) sid).intValue() == id;
        });

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("relogin", true);
        return result;
    }

    private Session validSession(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        Session session = sessions.get(token);
        if (session == null) {
            return null;
        }
        if (Instant.now().isAfter(session.expiresAt)) {
            sessions.remove(token);
            return null;
        }
        return session;
    }

    private Map<String, Object> profile(Map<String, Object> user) {
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("id", user.get("id"));
        profile.put("username", user.get("username"));
        profile.put("realName", user.get("realName"));
        profile.put("role", user.get("role"));
        return profile;
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static final class Session {
        private final Map<String, Object> profile;
        private final Instant expiresAt;

        private Session(Map<String, Object> profile, Instant expiresAt) {
            this.profile = profile;
            this.expiresAt = expiresAt;
        }
    }
}
