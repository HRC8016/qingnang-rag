package com.hlk.admin.web;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 报表管理
 *  GET /api/kb/report/summary
 */
@RestController
@RequestMapping("/api/kb/report")
public class ReportController {

    private final JdbcTemplate jdbc;

    public ReportController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/summary")
    public Map<String, Object> summary() {
        Map<String, Object> result = new LinkedHashMap<>();

        /* 月度入库趋势 */
        List<Map<String, Object>> months = jdbc.queryForList(
                "SELECT DATE_FORMAT(created_at, '%Y-%m') AS ym, COUNT(*) AS total " +
                        "FROM kb_document GROUP BY DATE_FORMAT(created_at, '%Y-%m') " +
                        "ORDER BY MIN(created_at)");
        result.put("months", months);

        /* 知识源维度报表 */
        List<Map<String, Object>> rawSources = jdbc.queryForList(
                "SELECT s.name AS name, COUNT(d.id) AS total, " +
                        "SUM(CASE WHEN d.index_status = '已索引' THEN 1 ELSE 0 END) AS indexed, " +
                        "SUM(CASE WHEN d.doc_status = '待同步' THEN 1 ELSE 0 END) AS pending, " +
                        "SUM(CASE WHEN d.doc_status = '同步失败' THEN 1 ELSE 0 END) AS failed, " +
                        "ROUND(AVG(d.size_kb), 1) AS avg_size " +
                        "FROM kb_source s LEFT JOIN kb_document d ON d.source_id = s.id " +
                        "GROUP BY s.id, s.name ORDER BY s.sort, s.id");
        List<Map<String, Object>> sources = new ArrayList<>();
        for (Map<String, Object> row : rawSources) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", row.get("name"));
            m.put("total", row.get("total"));
            m.put("indexed", row.get("indexed"));
            m.put("pending", row.get("pending"));
            m.put("failed", row.get("failed"));
            m.put("avgSize", row.get("avg_size"));
            sources.add(m);
        }
        result.put("sources", sources);

        /* 文档类型分布 */
        List<Map<String, Object>> types = jdbc.queryForList(
                "SELECT file_type AS type, COUNT(*) AS total FROM kb_document " +
                        "GROUP BY file_type ORDER BY total DESC");
        result.put("types", types);

        /* 关键指标 */
        Map<String, Object> metrics = new LinkedHashMap<>();
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT COUNT(*) AS total, " +
                        "SUM(CASE WHEN index_status = '已索引' THEN 1 ELSE 0 END) AS indexed, " +
                        "ROUND(AVG(size_kb), 1) AS avg_kb, ROUND(MAX(size_kb), 1) AS max_kb " +
                        "FROM kb_document");
        metrics.put("total", row.get("total"));
        metrics.put("indexed", row.get("indexed"));
        metrics.put("avgKb", row.get("avg_kb"));
        metrics.put("maxKb", row.get("max_kb"));
        Object totalObj = row.get("total");
        Object indexedObj = row.get("indexed");
        double rate = 0;
        if (totalObj instanceof Number t && t.doubleValue() > 0 && indexedObj instanceof Number i) {
            rate = i.doubleValue() / t.doubleValue() * 100;
        }
        metrics.put("indexRate", Math.round(rate * 10) / 10.0);
        metrics.put("thisMonth", jdbc.queryForObject(
                "SELECT COUNT(*) FROM kb_document WHERE DATE_FORMAT(created_at, '%Y-%m') = " +
                        "DATE_FORMAT(NOW(), '%Y-%m')", Long.class));
        List<Map<String, Object>> lastSync = jdbc.queryForList(
                "SELECT DATE_FORMAT(MAX(last_sync_at), '%Y-%m-%d %H:%i') AS t FROM kb_document " +
                        "WHERE last_sync_at IS NOT NULL");
        metrics.put("lastSync", lastSync.isEmpty() ? null : lastSync.get(0).get("t"));
        result.put("metrics", metrics);

        return result;
    }
}
