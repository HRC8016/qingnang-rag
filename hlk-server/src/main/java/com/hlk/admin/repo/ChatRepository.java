package com.hlk.admin.repo;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 问答历史会话：kb_chat_session / kb_chat_message
 */
@Repository
public class ChatRepository {

    private final JdbcTemplate jdbc;

    public ChatRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Map<String, Object>> listSessions(String keyword) {
        String sql = "SELECT id, title, msg_count, created_at, updated_at FROM kb_chat_session ";
        if (keyword != null && !keyword.isBlank()) {
            sql += "WHERE title LIKE ? ";
        }
        sql += "ORDER BY updated_at DESC, id DESC LIMIT 200";
        List<Map<String, Object>> rows = (keyword != null && !keyword.isBlank())
                ? jdbc.queryForList(sql, "%" + keyword.trim() + "%")
                : jdbc.queryForList(sql);
        return camelList(rows);
    }

    public Map<String, Object> findSession(long id) {
        List<Map<String, Object>> list = camelList(jdbc.queryForList(
                "SELECT id, title, msg_count, created_at, updated_at FROM kb_chat_session WHERE id = ?", id));
        return list.isEmpty() ? null : list.get(0);
    }

    public long createSession(String title) {
        KeyHolder holder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO kb_chat_session (title, msg_count) VALUES (?, 0)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, title == null || title.isBlank() ? "新对话" : title.trim());
            return ps;
        }, holder);
        Number key = holder.getKey();
        return key == null ? 0L : key.longValue();
    }

    public void renameSession(long id, String title) {
        jdbc.update("UPDATE kb_chat_session SET title = ?, updated_at = NOW() WHERE id = ?", title.trim(), id);
    }

    public void deleteSession(long id) {
        jdbc.update("DELETE FROM kb_chat_message WHERE session_id = ?", id);
        jdbc.update("DELETE FROM kb_chat_session WHERE id = ?", id);
    }

    public void clearAll() {
        jdbc.update("DELETE FROM kb_chat_message");
        jdbc.update("DELETE FROM kb_chat_session");
    }

    public List<Map<String, Object>> messages(long sessionId) {
        return camelList(jdbc.queryForList(
                "SELECT id, session_id, role, content, image_data, image_name, sources, created_at " +
                        "FROM kb_chat_message WHERE session_id = ? ORDER BY id ASC", sessionId));
    }

    /** 追加一条消息；用户首条消息自动成为会话标题 */
    public void appendMessage(long sessionId, String role, String content, String sourcesJson) {
        appendMessage(sessionId, role, content, sourcesJson, null, null);
    }

    /** 追加一条带缩略图的消息；图片只用于历史回看，不参与检索。 */
    public void appendMessage(long sessionId, String role, String content, String sourcesJson,
                              String imageData, String imageName) {
        jdbc.update("INSERT INTO kb_chat_message (session_id, role, content, image_data, image_name, sources) " +
                        "VALUES (?, ?, ?, ?, ?, ?)",
                sessionId, role, content, imageData, imageName, sourcesJson);

        Map<String, Object> session = findSession(sessionId);
        if (session != null && "user".equals(role)) {
            String currentTitle = String.valueOf(session.get("title"));
            if ("新对话".equals(currentTitle) || currentTitle.isBlank()) {
                String titleSource = content == null || content.isBlank() ? "图片问答" : content;
                String title = titleSource.length() > 40 ? titleSource.substring(0, 40) : titleSource;
                jdbc.update("UPDATE kb_chat_session SET title = ? WHERE id = ?", title, sessionId);
            }
        }
        jdbc.update("UPDATE kb_chat_session SET msg_count = msg_count + 1, updated_at = NOW() WHERE id = ?", sessionId);
    }

    private List<Map<String, Object>> camelList(List<Map<String, Object>> rows) {
        List<Map<String, Object>> out = new java.util.ArrayList<>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            row.forEach((k, v) -> {
                String camel = camel(k);
                if (v instanceof Timestamp) {
                    m.put(camel, ((Timestamp) v).toLocalDateTime()
                            .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
                } else if (v instanceof java.time.LocalDateTime) {
                    m.put(camel, ((java.time.LocalDateTime) v)
                            .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
                } else {
                    m.put(camel, v);
                }
            });
            out.add(m);
        }
        return out;
    }

    private String camel(String key) {
        StringBuilder sb = new StringBuilder();
        boolean up = false;
        for (char c : key.toCharArray()) {
            if (c == '_') { up = true; continue; }
            sb.append(up ? Character.toUpperCase(c) : c);
            up = false;
        }
        return sb.toString();
    }
}
