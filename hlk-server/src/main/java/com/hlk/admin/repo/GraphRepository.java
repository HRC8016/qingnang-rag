package com.hlk.admin.repo;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 知识图谱数据访问：kb_graph_node / kb_graph_edge / kb_graph_meta。
 */
@Repository
public class GraphRepository {

    private final JdbcTemplate jdbc;

    public GraphRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /* ---------------- 重建 ---------------- */

    public void clearAll() {
        jdbc.update("DELETE FROM kb_graph_edge");
        jdbc.update("DELETE FROM kb_graph_node");
        jdbc.update("DELETE FROM kb_graph_meta");
    }

    public long insertNode(String name, String category, String description,
                           String docTitle, String workspace, int weight) {
        KeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO kb_graph_node (name, category, description, doc_title, workspace, weight) " +
                            "VALUES (?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE weight = weight + VALUES(weight)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, name);
            ps.setString(2, category);
            ps.setString(3, description);
            ps.setString(4, docTitle);
            ps.setString(5, workspace);
            ps.setInt(6, weight);
            return ps;
        }, kh);
        Number key = kh.getKey();
        return key == null ? 0L : key.longValue();
    }

    public Long findNodeId(String name, String category) {
        List<Long> ids = jdbc.query("SELECT id FROM kb_graph_node WHERE name = ? AND category = ?",
                (rs, i) -> rs.getLong("id"), name, category);
        return ids.isEmpty() ? null : ids.get(0);
    }

    public void insertEdge(long sourceId, long targetId, String relation, String docTitle, int weight) {
        if (sourceId <= 0 || targetId <= 0) {
            return;
        }
        jdbc.update("INSERT INTO kb_graph_edge (source_id, target_id, relation, doc_title, weight) " +
                        "VALUES (?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE weight = weight + VALUES(weight)",
                sourceId, targetId, relation, docTitle, weight);
    }

    /* ---------------- 读取 ---------------- */

    public List<Map<String, Object>> listNodes() {
        String sql = "SELECT id, name, category, description, doc_title, workspace, weight " +
                "FROM kb_graph_node ORDER BY weight DESC, id";
        return camelList(jdbc.queryForList(sql));
    }

    public List<Map<String, Object>> listEdges() {
        String sql = "SELECT id, source_id, target_id, relation, doc_title, weight " +
                "FROM kb_graph_edge";
        return camelList(jdbc.queryForList(sql));
    }

    public Map<String, Object> findNode(long id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, name, category, description, doc_title, workspace, weight " +
                        "FROM kb_graph_node WHERE id = ?", id);
        return rows.isEmpty() ? null : camelMap(rows.get(0));
    }

    public List<Map<String, Object>> relatedNodes(long nodeId) {
        String sql = "SELECT n.id, n.name, n.category, n.description, e.relation, e.weight, " +
                "       CASE WHEN e.source_id = ? THEN '出' ELSE '入' END AS direction " +
                "FROM kb_graph_edge e JOIN kb_graph_node n " +
                "      ON (e.source_id = ? AND n.id = e.target_id) OR (e.target_id = ? AND n.id = e.source_id) " +
                "WHERE e.source_id = ? OR e.target_id = ? " +
                "ORDER BY e.weight DESC, n.weight DESC, n.id LIMIT 200";
        return camelList(jdbc.queryForList(sql, nodeId, nodeId, nodeId, nodeId, nodeId));
    }

    public List<Map<String, Object>> searchNodes(String q) {
        String sql = "SELECT id, name, category, description, doc_title, workspace, weight " +
                "FROM kb_graph_node WHERE name LIKE CONCAT('%', ?, '%') " +
                "ORDER BY weight DESC, id LIMIT 50";
        return camelList(jdbc.queryForList(sql, q == null ? "" : q.trim()));
    }

    public List<Map<String, Object>> categoryStats() {
        return camelList(jdbc.queryForList(
                "SELECT category, COUNT(*) AS count FROM kb_graph_node GROUP BY category ORDER BY count DESC"));
    }

    public List<Map<String, Object>> relationStats() {
        return camelList(jdbc.queryForList(
                "SELECT relation, COUNT(*) AS count FROM kb_graph_edge GROUP BY relation ORDER BY count DESC"));
    }

    public long countNodes() {
        Long c = jdbc.queryForObject("SELECT COUNT(*) FROM kb_graph_node", Long.class);
        return c == null ? 0 : c;
    }

    public long countEdges() {
        Long c = jdbc.queryForObject("SELECT COUNT(*) FROM kb_graph_edge", Long.class);
        return c == null ? 0 : c;
    }

    public void putMeta(String key, String value) {
        jdbc.update("INSERT INTO kb_graph_meta (k, v) VALUES (?, ?) ON DUPLICATE KEY UPDATE v = VALUES(v)", key, value);
    }

    public Map<String, String> allMeta() {
        Map<String, String> meta = new LinkedHashMap<>();
        jdbc.query("SELECT k, v FROM kb_graph_meta", rs -> {
            meta.put(rs.getString("k"), rs.getString("v"));
        });
        return meta;
    }

    /* ---------------- 工具 ---------------- */

    private List<Map<String, Object>> camelList(List<Map<String, Object>> rows) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            out.add(camelMap(row));
        }
        return out;
    }

    private Map<String, Object> camelMap(Map<String, Object> row) {
        Map<String, Object> out = new LinkedHashMap<>();
        row.forEach((k, v) -> out.put(toCamel(k), v));
        return out;
    }

    private String toCamel(String key) {
        StringBuilder sb = new StringBuilder();
        boolean upper = false;
        for (char c : key.toCharArray()) {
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
