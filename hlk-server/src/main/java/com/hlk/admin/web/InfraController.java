package com.hlk.admin.web;

import com.hlk.admin.client.AnythingLlmClient;
import com.hlk.admin.repo.KbRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;

import java.lang.management.ManagementFactory;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 基础设施监控：逐个探测依赖组件是否在线、耗时多少
 *  GET /api/kb/infra/status
 */
@RestController
@RequestMapping("/api/kb/infra")
public class InfraController {

    private final KbRepository repo;
    private final AnythingLlmClient llmClient;
    private final RestTemplate restTemplate;
    private final JdbcTemplate jdbc;

    @Value("${hlk.ollama.base-url:http://127.0.0.1:11434}")
    private String ollamaBaseUrl;

    public InfraController(KbRepository repo, AnythingLlmClient llmClient,
                           RestTemplate restTemplate, JdbcTemplate jdbc) {
        this.repo = repo;
        this.llmClient = llmClient;
        this.restTemplate = restTemplate;
        this.jdbc = jdbc;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        List<Map<String, Object>> components = new ArrayList<>();

        /* 1. 后端自身 */
        long uptimeMs = ManagementFactory.getRuntimeMXBean().getUptime();
        Map<String, Object> self = component("后端服务", "应用服务", "http://localhost:8080");
        self.put("status", "正常");
        self.put("latencyMs", 1);
        self.put("detail", "Java " + System.getProperty("java.version") + " · 已运行 " + humanUptime(uptimeMs));
        components.add(self);

        /* 2. AnythingLLM */
        Map<String, Object> anything = component("AnythingLLM", "知识库引擎", llmClient.baseUrl());
        long t0 = System.nanoTime();
        try {
            List<Map<String, Object>> workspaces = llmClient.listWorkspaces();
            anything.put("status", "正常");
            anything.put("latencyMs", (System.nanoTime() - t0) / 1_000_000);
            anything.put("detail", workspaces.size() + " 个工作区 · API Key " + llmClient.apiKeyMasked());
        } catch (Exception e) {
            anything.put("status", "异常");
            anything.put("latencyMs", (System.nanoTime() - t0) / 1_000_000);
            anything.put("detail", shorten(e.getMessage()));
        }
        components.add(anything);

        /* 3. Ollama */
        Map<String, Object> ollama = component("Ollama 模型服务", "大模型推理", ollamaBaseUrl);
        long t1 = System.nanoTime();
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> resp = restTemplate.getForObject(ollamaBaseUrl + "/api/tags", Map.class);
            List<Map<String, Object>> models = resp == null ? List.of()
                    : (List<Map<String, Object>>) resp.getOrDefault("models", List.of());
            List<String> names = new ArrayList<>();
            for (Map<String, Object> m : models) {
                Object n = m.get("name");
                if (n != null) {
                    names.add(String.valueOf(n).replace(":latest", ""));
                }
            }
            ollama.put("status", "正常");
            ollama.put("latencyMs", (System.nanoTime() - t1) / 1_000_000);
            ollama.put("detail", names.size() + " 个模型 · " + String.join(" / ", names));
        } catch (Exception e) {
            ollama.put("status", "异常");
            ollama.put("latencyMs", (System.nanoTime() - t1) / 1_000_000);
            ollama.put("detail", shorten(e.getMessage()));
        }
        components.add(ollama);

        /* 4. MySQL */
        Map<String, Object> mysql = component("MySQL 元数据库", "关系型数据库", "127.0.0.1:3306 / hlk_kb");
        long t2 = System.nanoTime();
        long dbSizeKb = 0;
        long tableCount = 0;
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            Map<String, Object> sizeRow = jdbc.queryForMap(
                    "SELECT ROUND(SUM(data_length + index_length) / 1024, 1) AS kb, COUNT(*) AS tbl " +
                            "FROM information_schema.tables WHERE table_schema = 'hlk_kb'");
            dbSizeKb = sizeRow.get("kb") == null ? 0 : ((Number) sizeRow.get("kb")).longValue();
            tableCount = sizeRow.get("tbl") == null ? 0 : ((Number) sizeRow.get("tbl")).longValue();
            mysql.put("status", "正常");
            mysql.put("latencyMs", (System.nanoTime() - t2) / 1_000_000);
            mysql.put("detail", tableCount + " 张表 · 数据 " + (dbSizeKb / 1024.0 >= 1
                    ? String.format("%.2f MB", dbSizeKb / 1024.0)
                    : dbSizeKb + " KB"));
        } catch (Exception e) {
            mysql.put("status", "异常");
            mysql.put("latencyMs", (System.nanoTime() - t2) / 1_000_000);
            mysql.put("detail", shorten(e.getMessage()));
        }
        components.add(mysql);

        /* 5. 向量库（AnythingLLM 内嵌 LanceDB） */
        Map<String, Object> vector = component("LanceDB 向量库", "向量数据库", "anythingllm / storage / lancedb");
        int vectorDocCount = 0;
        String vectorStatus = "正常";
        long t3 = System.nanoTime();
        for (Map<String, Object> s : repo.listSources()) {
            Object slug = s.get("slug");
            if (slug == null || String.valueOf(slug).isBlank()) {
                continue;
            }
            try {
                vectorDocCount += llmClient.workspaceDocuments(String.valueOf(slug)).size();
            } catch (Exception e) {
                vectorStatus = "异常";
            }
        }
        vector.put("status", vectorStatus);
        vector.put("latencyMs", (System.nanoTime() - t3) / 1_000_000);
        vector.put("detail", vectorDocCount + " 份文档已生成向量");
        components.add(vector);

        /* 汇总统计 */
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("sourceCount", jdbc.queryForObject("SELECT COUNT(*) FROM kb_source", Long.class));
        stats.put("docCount", jdbc.queryForObject("SELECT COUNT(*) FROM kb_document", Long.class));
        stats.put("indexedCount", jdbc.queryForObject(
                "SELECT COUNT(*) FROM kb_document WHERE index_status = '已索引'", Long.class));
        stats.put("vectorDocCount", vectorDocCount);
        stats.put("dbSizeKb", dbSizeKb);
        stats.put("tableCount", tableCount);
        stats.put("uptime", humanUptime(uptimeMs));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("checkedAt", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        result.put("components", components);
        result.put("stats", stats);
        return result;
    }

    private Map<String, Object> component(String name, String type, String endpoint) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("type", type);
        m.put("endpoint", endpoint);
        m.put("status", "未知");
        m.put("latencyMs", null);
        m.put("detail", "");
        return m;
    }

    private String humanUptime(long ms) {
        long totalMin = ms / 60000;
        long day = totalMin / (60 * 24);
        long hour = (totalMin % (60 * 24)) / 60;
        long min = totalMin % 60;
        if (day > 0) {
            return day + " 天 " + hour + " 小时";
        }
        if (hour > 0) {
            return hour + " 小时 " + min + " 分";
        }
        return min + " 分";
    }

    private String shorten(String s) {
        if (s == null) {
            return "未知错误";
        }
        return s.length() > 120 ? s.substring(0, 120) + "…" : s;
    }
}
