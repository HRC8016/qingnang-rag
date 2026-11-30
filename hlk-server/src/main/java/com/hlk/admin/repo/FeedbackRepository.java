package com.hlk.admin.repo;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 问答反馈：问答页提交，后台查看并标记已处理。
 */
@Repository
public class FeedbackRepository {

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public FeedbackRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public long insert(Long sessionId, String question, String answer,
                       String rating, String reason, Object sources) {
        String sourcesJson = null;
        if (sources != null) {
            try {
                sourcesJson = objectMapper.writeValueAsString(sources);
            } catch (Exception ignored) {
                sourcesJson = null;
            }
        }
        jdbc.update("INSERT INTO kb_feedback " +
                        "(session_id, question, answer, rating, reason, sources_json, status) " +
                        "VALUES (?, ?, ?, ?, ?, ?, '待处理')",
                sessionId, question, answer, rating, reason, sourcesJson);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    public List<Map<String, Object>> list(String rating, String status, int limit) {
        StringBuilder sql = new StringBuilder(
                "SELECT id, session_id, question, answer, rating, reason, status, " +
                        "created_at, handled_at FROM kb_feedback WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (rating != null && !rating.isBlank()) {
            sql.append(" AND rating = ?");
            params.add(rating.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            params.add(status.trim());
        }
        sql.append(" ORDER BY id DESC LIMIT ?");
        params.add(limit);
        return jdbc.query(sql.toString(), (rs, rowNum) -> mapRow(rs), params.toArray());
    }

    public Map<String, Object> stats() {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", count("SELECT COUNT(*) FROM kb_feedback"));
        stats.put("pending", count("SELECT COUNT(*) FROM kb_feedback WHERE status = '待处理'"));
        stats.put("notHelpful", count("SELECT COUNT(*) FROM kb_feedback WHERE rating = 'not_helpful'"));
        stats.put("handled", count("SELECT COUNT(*) FROM kb_feedback WHERE status = '已处理'"));
        return stats;
    }

    public int handle(long id) {
        return jdbc.update("UPDATE kb_feedback SET status = '已处理', handled_at = NOW() " +
                "WHERE id = ? AND status <> '已处理'", id);
    }

    private long count(String sql) {
        Long n = jdbc.queryForObject(sql, Long.class);
        return n == null ? 0 : n;
    }

    private Map<String, Object> mapRow(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", rs.getLong("id"));
        Object sessionId = rs.getObject("session_id");
        row.put("sessionId", sessionId == null ? null : rs.getLong("session_id"));
        row.put("question", rs.getString("question"));
        row.put("answer", rs.getString("answer"));
        row.put("rating", rs.getString("rating"));
        row.put("reason", rs.getString("reason"));
        row.put("status", rs.getString("status"));
        row.put("createdAt", rs.getTimestamp("created_at"));
        row.put("handledAt", rs.getTimestamp("handled_at"));
        return row;
    }
}
