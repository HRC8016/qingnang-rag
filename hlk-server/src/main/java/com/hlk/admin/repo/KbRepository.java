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
 * 数据访问层：全部使用 JdbcTemplate 直接操作 MySQL 台账表
 */
@Repository
public class KbRepository {

    private final JdbcTemplate jdbc;

    public KbRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /* ---------------- 知识源 ---------------- */
    public List<Map<String, Object>> listSources() {
        String sql = "SELECT id, name, slug, doc_count, status FROM kb_source ORDER BY sort, id";
        return camelList(jdbc.queryForList(sql));
    }

    /** 知识源管理页用：带排序、状态、创建时间 */
    public List<Map<String, Object>> listSourcesFull() {
        String sql = "SELECT id, name, slug, doc_count, sort, status, created_at " +
                "FROM kb_source ORDER BY sort, id";
        return camelList(jdbc.queryForList(sql));
    }

    public int nextSort() {
        Integer max = jdbc.queryForObject("SELECT COALESCE(MAX(sort), 0) FROM kb_source", Integer.class);
        return (max == null ? 0 : max) + 1;
    }

    public void insertSource(String name, String slug, int sort) {
        jdbc.update("INSERT INTO kb_source (name, slug, doc_count, sort, status, created_at) " +
                "VALUES (?, ?, 0, ?, '启用', NOW())", name, slug, sort);
    }

    public void updateSource(int id, String name, String status, Integer sort) {
        StringBuilder sql = new StringBuilder("UPDATE kb_source SET ");
        List<Object> args = new ArrayList<>();
        if (name != null && !name.isBlank()) {
            sql.append("name = ?, ");
            args.add(name.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append("status = ?, ");
            args.add(status.trim());
        }
        if (sort != null) {
            sql.append("sort = ?, ");
            args.add(sort);
        }
        sql.setLength(sql.length() - 2);
        sql.append(" WHERE id = ?");
        args.add(id);
        jdbc.update(sql.toString(), args.toArray());
    }

    /** 删除知识源：连带删除台账里该知识源的文档记录 */
    public void deleteSourceCascade(int id) {
        jdbc.update("DELETE FROM kb_document WHERE source_id = ?", id);
        jdbc.update("DELETE FROM kb_source WHERE id = ?", id);
    }

    /* ---------------- 文档分页查询 ---------------- */
    public List<Map<String, Object>> pageDocuments(String name, String docStatus,
                                                   String indexStatus, Integer sourceId,
                                                   int offset, int size) {
        StringBuilder sql = new StringBuilder(
                "SELECT d.id, d.title, d.file_type, d.size_kb, d.doc_status, d.index_status, " +
                "       d.last_sync_at, d.source_id, s.name AS source_name " +
                "FROM kb_document d LEFT JOIN kb_source s ON s.id = d.source_id WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        appendConditions(sql, args, name, docStatus, indexStatus, sourceId);
        sql.append(" ORDER BY d.id LIMIT ? OFFSET ?");
        args.add(size);
        args.add(offset);
        return camelList(jdbc.queryForList(sql.toString(), args.toArray()));
    }

    public long countDocuments(String name, String docStatus,
                               String indexStatus, Integer sourceId) {
        StringBuilder sql = new StringBuilder(
                "SELECT COUNT(*) FROM kb_document d WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        appendConditions(sql, args, name, docStatus, indexStatus, sourceId);
        Long c = jdbc.queryForObject(sql.toString(), Long.class, args.toArray());
        return c == null ? 0L : c;
    }

    private void appendConditions(StringBuilder sql, List<Object> args, String name,
                                  String docStatus, String indexStatus, Integer sourceId) {
        if (name != null && !name.isBlank()) {
            sql.append(" AND d.title LIKE CONCAT('%', ?, '%')");
            args.add(name.trim());
        }
        if (docStatus != null && !docStatus.isBlank()) {
            sql.append(" AND d.doc_status = ?");
            args.add(docStatus.trim());
        }
        if (indexStatus != null && !indexStatus.isBlank()) {
            sql.append(" AND d.index_status = ?");
            args.add(indexStatus.trim());
        }
        if (sourceId != null && sourceId > 0) {
            sql.append(" AND d.source_id = ?");
            args.add(sourceId);
        }
    }

    /* ---------------- 同步 / 删除 ---------------- */
    public void updateSync(Long id, String docStatus, String indexStatus) {
        String sql = "UPDATE kb_document SET doc_status = ?, index_status = ?, last_sync_at = NOW() WHERE id = ?";
        jdbc.update(sql, docStatus, indexStatus, id);
    }

    public void deleteDocument(Long id) {
        jdbc.update("DELETE FROM kb_document WHERE id = ?", id);
    }

    /** 台账内改别名/改类型（AnythingLLM 无改标题接口，仅同步本地台账显示名） */
    public void updateDocumentMeta(Long id, String title, String fileType) {
        jdbc.update("UPDATE kb_document SET title = ?, file_type = ? WHERE id = ?", title, fileType, id);
    }

    public void insertLog(Long docId, String action, String result, String message) {
        jdbc.update("INSERT INTO kb_sync_log (document_id, action, result, message) VALUES (?, ?, ?, ?)",
                docId, action, result, message);
    }

    /* ---------------- 设备型号 / 知识标识 ---------------- */
    public List<Map<String, Object>> listDeviceModels() {
        return camelList(jdbc.queryForList(
                "SELECT id, code, name, remark FROM kb_device_model ORDER BY id"));
    }

    /** 设备型号管理页：带创建时间 */
    public List<Map<String, Object>> listDeviceModelsFull() {
        return camelList(jdbc.queryForList(
                "SELECT id, code, name, remark, created_at FROM kb_device_model ORDER BY id"));
    }

    public int countDeviceByCode(String code) {
        Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM kb_device_model WHERE code = ?", Integer.class, code);
        return c == null ? 0 : c;
    }

    public void insertDeviceModel(String code, String name, String remark) {
        jdbc.update("INSERT INTO kb_device_model (code, name, remark, created_at) VALUES (?, ?, ?, NOW())",
                code, name, remark);
    }

    public void updateDeviceModel(int id, String code, String name, String remark) {
        jdbc.update("UPDATE kb_device_model SET code = ?, name = ?, remark = ? WHERE id = ?",
                code, name, remark, id);
    }

    public void deleteDeviceModel(int id) {
        jdbc.update("DELETE FROM kb_device_model WHERE id = ?", id);
    }

    public List<Map<String, Object>> listTags() {
        return camelList(jdbc.queryForList(
                "SELECT id, name, color FROM kb_tag ORDER BY id"));
    }

    /** 知识标识管理页：带创建时间 */
    public List<Map<String, Object>> listTagsFull() {
        return camelList(jdbc.queryForList(
                "SELECT id, name, color, created_at FROM kb_tag ORDER BY id"));
    }

    public int countTagByName(String name) {
        Integer c = jdbc.queryForObject("SELECT COUNT(*) FROM kb_tag WHERE name = ?", Integer.class, name);
        return c == null ? 0 : c;
    }

    public void insertTag(String name, String color) {
        jdbc.update("INSERT INTO kb_tag (name, color, created_at) VALUES (?, ?, NOW())", name, color);
    }

    public void updateTag(int id, String name, String color) {
        jdbc.update("UPDATE kb_tag SET name = ?, color = ? WHERE id = ?", name, color, id);
    }

    public void deleteTag(int id) {
        jdbc.update("DELETE FROM kb_tag WHERE id = ?", id);
    }

    /* ---------------- 概览统计 ---------------- */
    public Map<String, Object> statsOverview() {
        String sql = "SELECT COUNT(*) AS doc_total, " +
                "SUM(CASE WHEN index_status = '已索引' THEN 1 ELSE 0 END) AS indexed, " +
                "SUM(CASE WHEN doc_status = '待同步' THEN 1 ELSE 0 END) AS pending, " +
                "SUM(CASE WHEN doc_status = '同步失败' THEN 1 ELSE 0 END) AS failed " +
                "FROM kb_document";
        Map<String, Object> row = jdbc.queryForMap(sql);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("docTotal", row.get("doc_total"));
        result.put("indexed", row.get("indexed"));
        result.put("pending", row.get("pending"));
        result.put("failed", row.get("failed"));
        result.put("sourceCount", jdbc.queryForObject("SELECT COUNT(*) FROM kb_source", Long.class));
        return result;
    }

    /* ---------------- 新增文档 ---------------- */
    public void insertDocument(int sourceId, String docId, String title, String fileType,
                               double sizeKb, String docStatus, String indexStatus, String docpath) {
        String sql = "INSERT INTO kb_document " +
                "(source_id, doc_id, title, file_type, size_kb, doc_status, index_status, docpath, last_sync_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, NOW())";
        jdbc.update(sql, sourceId, docId, title, fileType, sizeKb, docStatus, indexStatus, docpath);
        jdbc.update("UPDATE kb_source SET doc_count = doc_count + 1 WHERE id = ?", sourceId);
    }

    /* ---------------- 知识源详情 ---------------- */
    public Map<String, Object> findSource(Integer id) {
        List<Map<String, Object>> list = camelList(jdbc.queryForList(
                "SELECT id, name, slug FROM kb_source WHERE id = ?", id));
        return list.isEmpty() ? null : list.get(0);
    }

    /* ---------------- 初始化同步用 ---------------- */
    public Map<String, Object> findDocByDocpath(String docpath) {
        List<Map<String, Object>> list = camelList(jdbc.queryForList(
                "SELECT * FROM kb_document WHERE docpath = ? LIMIT 1", docpath));
        return list.isEmpty() ? null : list.get(0);
    }

    public Map<String, Object> findDocByTitle(int sourceId, String title) {
        List<Map<String, Object>> list = camelList(jdbc.queryForList(
                "SELECT * FROM kb_document WHERE source_id = ? AND title = ? LIMIT 1", sourceId, title));
        return list.isEmpty() ? null : list.get(0);
    }

    public void markDocSynced(long id, String docpath) {
        jdbc.update("UPDATE kb_document SET docpath = ?, doc_status = '同步成功', " +
                "index_status = '已索引', last_sync_at = NOW() WHERE id = ?", docpath, id);
    }

    /** 导入源文档用：全部台账（id / source_id / title / file_type / doc_status / docpath） */
    public List<Map<String, Object>> listAllDocuments() {
        String sql = "SELECT id, source_id, title, file_type, doc_status, docpath " +
                "FROM kb_document ORDER BY source_id, id";
        return camelList(jdbc.queryForList(sql));
    }

    public void updateRemoteDocId(long id, String remoteDocId) {
        jdbc.update("UPDATE kb_document SET doc_id = ? WHERE id = ?", remoteDocId, id);
    }

    /** 台账里有、但知识库工作区里没有的 docpath（用于补挂） */
    public List<String> docpathsNotIn(int sourceId, List<String> existed) {
        List<String> all = jdbc.queryForList(
                "SELECT docpath FROM kb_document WHERE source_id = ? " +
                        "AND docpath IS NOT NULL AND docpath <> ''", String.class, sourceId);
        List<String> missing = new java.util.ArrayList<>();
        for (String p : all) {
            if (!existed.contains(p)) {
                missing.add(p);
            }
        }
        return missing;
    }

    /** 重算各知识源文档数 */
    public void refreshSourceDocCount() {
        jdbc.update("UPDATE kb_source s SET doc_count = " +
                "(SELECT COUNT(*) FROM kb_document d WHERE d.source_id = s.id)");
    }

    /* ---------------- 分析页统计 ---------------- */
    public List<Map<String, Object>> sourceDistribution() {
        String sql = "SELECT s.name AS name, COUNT(d.id) AS total, " +
                "SUM(CASE WHEN d.index_status = '已索引' THEN 1 ELSE 0 END) AS indexed " +
                "FROM kb_source s LEFT JOIN kb_document d ON d.source_id = s.id " +
                "GROUP BY s.id, s.name ORDER BY s.sort, s.id";
        return camelList(jdbc.queryForList(sql));
    }

    public List<Map<String, Object>> statusDistribution() {
        return camelList(jdbc.queryForList(
                "SELECT doc_status, COUNT(*) AS total FROM kb_document " +
                        "GROUP BY doc_status ORDER BY total DESC"));
    }

    /** 最近 N 个有同步记录的日期（按日期升序返回，便于折线图从左到右） */
    public List<Map<String, Object>> syncTrend(int days) {
        int n = Math.min(Math.max(days, 1), 50);
        String sql = "SELECT DATE_FORMAT(last_sync_at, '%m-%d') AS dt, COUNT(*) AS total " +
                "FROM kb_document WHERE last_sync_at IS NOT NULL " +
                "GROUP BY DATE_FORMAT(last_sync_at, '%m-%d') " +
                "ORDER BY MIN(last_sync_at) ASC LIMIT " + n;
        return camelList(jdbc.queryForList(sql));
    }

    public List<Map<String, Object>> recentDocs(int limit) {
        return camelList(jdbc.queryForList(
                "SELECT d.id, d.title, d.doc_status, d.index_status, d.last_sync_at, s.name AS source_name " +
                        "FROM kb_document d LEFT JOIN kb_source s ON s.id = d.source_id " +
                        "ORDER BY d.id DESC LIMIT ?", limit));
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
