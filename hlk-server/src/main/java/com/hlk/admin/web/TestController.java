package com.hlk.admin.web;

import com.hlk.admin.client.AnythingLlmClient;
import com.hlk.admin.repo.KbRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 测试功能管理：向量检索调试（只查向量库，不调用大模型）
 *  POST /api/kb/test/retrieve
 */
@RestController
@RequestMapping("/api/kb/test")
public class TestController {

    private final KbRepository repo;
    private final AnythingLlmClient llmClient;

    public TestController(KbRepository repo, AnythingLlmClient llmClient) {
        this.repo = repo;
        this.llmClient = llmClient;
    }

    @PostMapping("/retrieve")
    public Map<String, Object> retrieve(@RequestBody Map<String, Object> body) {
        String query = body.get("query") == null ? "" : String.valueOf(body.get("query")).trim();
        if (query.isEmpty()) {
            throw new IllegalArgumentException("请输入要检索的问题");
        }
        String slug = body.get("slug") == null ? "" : String.valueOf(body.get("slug")).trim();
        int topN = body.get("topN") == null ? 6 : Integer.parseInt(String.valueOf(body.get("topN")));
        double threshold = body.get("threshold") == null ? 0.3
                : Double.parseDouble(String.valueOf(body.get("threshold")));

        List<Map<String, Object>> sources = repo.listSources();
        List<Map<String, Object>> hits = new ArrayList<>();
        List<Map<String, Object>> searched = new ArrayList<>();
        long start = System.nanoTime();

        for (Map<String, Object> s : sources) {
            String sSlug = s.get("slug") == null ? "" : String.valueOf(s.get("slug"));
            String sName = s.get("name") == null ? "" : String.valueOf(s.get("name"));
            if (sSlug.isEmpty()) {
                continue;
            }
            if (!slug.isEmpty() && !slug.equals(sSlug)) {
                continue;
            }
            Object status = s.get("status");
            if (status != null && !"启用".equals(String.valueOf(status)) && slug.isEmpty()) {
                continue;
            }

            int count = 0;
            try {
                List<Map<String, Object>> results = llmClient.vectorSearch(sSlug, query, topN, threshold);
                count = results.size();
                for (Map<String, Object> r : results) {
                    Map<String, Object> hit = new LinkedHashMap<>();
                    hit.put("source", sName);
                    hit.put("slug", sSlug);
                    hit.put("score", r.get("score"));
                    hit.put("distance", r.get("distance"));
                    hit.put("text", cleanText(r.get("text")));
                    hit.put("rawLength", rawLength(r.get("text")));
                    Object meta = r.get("metadata");
                    if (meta instanceof Map<?, ?> m) {
                        hit.put("title", m.get("title"));
                    }
                    hits.add(hit);
                }
            } catch (Exception e) {
                Map<String, Object> err = new LinkedHashMap<>();
                err.put("source", sName);
                err.put("error", e.getMessage());
                searched.add(err);
                continue;
            }
            Map<String, Object> ok = new LinkedHashMap<>();
            ok.put("source", sName);
            ok.put("count", count);
            searched.add(ok);
        }

        hits.sort(Comparator.comparingDouble(h -> {
            Object s = h.get("score");
            return s instanceof Number n ? -n.doubleValue() : 0;
        }));
        if (hits.size() > topN) {
            hits = new ArrayList<>(hits.subList(0, topN));
        }
        for (int i = 0; i < hits.size(); i++) {
            hits.get(i).put("rank", i + 1);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("query", query);
        result.put("elapsedMs", (System.nanoTime() - start) / 1_000_000);
        result.put("hits", hits);
        result.put("searched", searched);
        return result;
    }

    /** 去掉 AnythingLLM 注入的 document_metadata 头，只留正文 */
    private String cleanText(Object textObj) {
        if (textObj == null) {
            return "";
        }
        String text = String.valueOf(textObj);
        int end = text.indexOf("</document_metadata>");
        if (text.startsWith("<document_metadata>") && end > 0) {
            text = text.substring(end + "</document_metadata>".length()).trim();
        }
        return text;
    }

    private int rawLength(Object textObj) {
        return textObj == null ? 0 : String.valueOf(textObj).length();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> badRequest(IllegalArgumentException e) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("message", e.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(res);
    }
}
