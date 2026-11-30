package com.hlk.admin.repo;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 系统管理相关：账号 / 参数 / 同步日志
 */
@Repository
public class SystemRepository {

    private final JdbcTemplate jdbc;

    public SystemRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /* ---------------- 账号 ---------------- */
    public List<Map<String, Object>> users() {
        return camelList(jdbc.queryForList(
                "SELECT id, username, real_name, role, status, last_login, created_at " +
                        "FROM kb_user ORDER BY id"));
    }

    public Map<String, Object> findUser(int id) {
        List<Map<String, Object>> list = camelList(jdbc.queryForList(
                "SELECT * FROM kb_user WHERE id = ?", id));
        return list.isEmpty() ? null : list.get(0);
    }

    public boolean usernameExists(String username) {
        Integer c = jdbc.queryForObject(
                "SELECT COUNT(*) FROM kb_user WHERE username = ?", Integer.class, username);
        return c != null && c > 0;
    }

    /** 登录校验专用：只在这里读取 password_hash，普通账号列表不会返回密码字段。 */
    public Map<String, Object> findLoginUser(String username) {
        List<Map<String, Object>> list = camelList(jdbc.queryForList(
                "SELECT id, username, real_name, role, status, password_hash " +
                        "FROM kb_user WHERE username = ?", username));
        return list.isEmpty() ? null : list.get(0);
    }

    public void touchLogin(int id) {
        jdbc.update("UPDATE kb_user SET last_login = NOW() WHERE id = ?", id);
    }

    public void insertUser(String username, String realName, String role, String status, String passwordHash) {
        jdbc.update("INSERT INTO kb_user (username, real_name, role, status, password_hash) VALUES (?, ?, ?, ?, ?)",
                username, realName, role, status, passwordHash);
    }

    public void updateUser(int id, String realName, String role, String status) {
        jdbc.update("UPDATE kb_user SET real_name = ?, role = ?, status = ? WHERE id = ?",
                realName, role, status, id);
    }

    public void updatePasswordHash(int id, String passwordHash) {
        jdbc.update("UPDATE kb_user SET password_hash = ? WHERE id = ?", passwordHash, id);
    }

    public void deleteUser(int id) {
        jdbc.update("DELETE FROM kb_user WHERE id = ?", id);
    }

    /* ---------------- 参数 ---------------- */
    public List<Map<String, Object>> settings() {
        return camelList(jdbc.queryForList("SELECT k, v, remark FROM kb_setting ORDER BY k"));
    }

    public void updateSetting(String k, String v) {
        jdbc.update("UPDATE kb_setting SET v = ? WHERE k = ?", v, k);
    }

    /* ---------------- 同步日志 ---------------- */
    public List<Map<String, Object>> logs(int limit) {
        int n = Math.min(Math.max(limit, 1), 200);
        return camelList(jdbc.queryForList(
                "SELECT l.id, l.action, l.result, l.message, l.created_at, d.title AS doc_title " +
                        "FROM kb_sync_log l LEFT JOIN kb_document d ON d.id = l.document_id " +
                        "ORDER BY l.id DESC LIMIT " + n));
    }

    /* ---------------- 汇总 ---------------- */
    public Map<String, Object> overview() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userTotal", jdbc.queryForObject("SELECT COUNT(*) FROM kb_user", Long.class));
        m.put("userEnabled", jdbc.queryForObject(
                "SELECT COUNT(*) FROM kb_user WHERE status = '启用'", Long.class));
        m.put("sourceTotal", jdbc.queryForObject("SELECT COUNT(*) FROM kb_source", Long.class));
        m.put("docTotal", jdbc.queryForObject("SELECT COUNT(*) FROM kb_document", Long.class));
        m.put("logTotal", jdbc.queryForObject("SELECT COUNT(*) FROM kb_sync_log", Long.class));
        m.put("settingTotal", jdbc.queryForObject("SELECT COUNT(*) FROM kb_setting", Long.class));
        return m;
    }

    /* ---------------- 下划线 -> 驼峰 ---------------- */
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private List<Map<String, Object>> camelList(List<Map<String, Object>> rows) {
        List<Map<String, Object>> list = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : row.entrySet()) {
                Object v = e.getValue();
                if (v instanceof Timestamp) {
                    v = ((Timestamp) v).toLocalDateTime().format(DATE_FMT);
                } else if (v instanceof java.time.LocalDateTime) {
                    v = ((java.time.LocalDateTime) v).format(DATE_FMT);
                }
                m.put(camel(e.getKey()), v);
            }
            list.add(m);
        }
        return list;
    }

    private String camel(String key) {
        String lower = key.toLowerCase();
        StringBuilder sb = new StringBuilder(lower.length());
        boolean upper = false;
        for (char c : lower.toCharArray()) {
            if (c == '_') {
                upper = true;
            } else if (upper) {
                sb.append(Character.toUpperCase(c));
                upper = false;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
