package com.hlk.admin.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AnythingLLM 客户端：上传文档 + 挂载到工作区（生成向量索引）
 */
@Component
public class AnythingLlmClient {

    private final RestTemplate restTemplate;

    @Value("${hlk.anythingllm.base-url}")
    private String baseUrl;

    @Value("${hlk.anythingllm.api-key}")
    private String apiKey;

    public AnythingLlmClient(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    private HttpHeaders authHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(apiKey);
        return headers;
    }

    /**
     * 上传文档到 AnythingLLM（本地文档库）
     *
     * @return 文档信息，含 id / title / location
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> upload(byte[] bytes, String filename) {
        MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        parts.add("file", new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return filename;
            }
        });

        HttpHeaders headers = authHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);

        HttpEntity<MultiValueMap<String, Object>> request = new HttpEntity<>(parts, headers);
        Map<String, Object> resp = restTemplate.postForObject(
                baseUrl + "/document/upload", request, Map.class);

        if (resp == null || !Boolean.TRUE.equals(resp.get("success"))) {
            throw new IllegalStateException("AnythingLLM 上传失败：" + resp);
        }
        List<Map<String, Object>> docs = (List<Map<String, Object>>) resp.get("documents");
        if (docs == null || docs.isEmpty()) {
            throw new IllegalStateException("AnythingLLM 上传未返回文档信息");
        }
        return docs.get(0);
    }

    /**
     * 把文档挂到指定工作区并生成向量（批量）
     */
    @SuppressWarnings("unchecked")
    public void attachToWorkspace(String slug, List<String> docpaths) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("adds", docpaths);
        body.put("deletes", List.of());

        HttpHeaders headers = authHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);
        String url = baseUrl + "/workspace/" + slug + "/update-embeddings";
        restTemplate.exchange(url, HttpMethod.POST, request, Map.class);
    }

    /**
     * 查询工作区已挂载的文档
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> workspaceDocuments(String slug) {
        String url = baseUrl + "/workspace/" + slug;
        HttpEntity<Void> request = new HttpEntity<>(authHeaders());
        Map<String, Object> resp = restTemplate.exchange(url, HttpMethod.GET, request, Map.class).getBody();
        if (resp == null) {
            return List.of();
        }
        // AnythingLLM 返回的 workspace 可能是对象，也可能是单元素数组
        Object wsObj = resp.get("workspace");
        Map<String, Object> workspace = null;
        if (wsObj instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof Map) {
            workspace = (Map<String, Object>) list.get(0);
        } else if (wsObj instanceof Map) {
            workspace = (Map<String, Object>) wsObj;
        }
        if (workspace == null) {
            return List.of();
        }
        Object docs = workspace.get("documents");
        return docs instanceof List ? (List<Map<String, Object>>) docs : List.of();
    }

    /**
     * 把文档挂到指定工作区并生成向量（单个）
     */
    public void attachToWorkspace(String slug, String docpath) {
        attachToWorkspace(slug, List.of(docpath));
    }

    /**
     * 从 AnythingLLM 删除物理文档
     */
    public void removeDocument(String docpath) {
        Map<String, Object> body = Map.of("names", List.of(docpath));
        HttpHeaders headers = authHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);
        restTemplate.exchange(baseUrl + "/system/remove-documents", HttpMethod.DELETE, request, Map.class);
    }

    /**
     * 新建工作区（知识源），返回含 slug 的工作区信息
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> createWorkspace(String name) {
        Map<String, Object> body = Map.of("name", name);
        HttpHeaders headers = authHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);
        Map<String, Object> resp = restTemplate.postForObject(
                baseUrl + "/workspace/new", request, Map.class);
        if (resp == null) {
            throw new IllegalStateException("AnythingLLM 新建工作区无返回");
        }
        Object ws = resp.get("workspace");
        if (ws instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof Map) {
            return (Map<String, Object>) list.get(0);
        }
        if (ws instanceof Map) {
            return (Map<String, Object>) ws;
        }
        throw new IllegalStateException("AnythingLLM 新建工作区返回结构异常：" + resp);
    }

    /**
     * 删除工作区（知识源）
     * 注意：AnythingLLM 该接口返回 text/plain，不能用 Map 接收
     */
    public void deleteWorkspace(String slug) {
        HttpHeaders headers = authHeaders();
        HttpEntity<Void> request = new HttpEntity<>(headers);
        restTemplate.exchange(baseUrl + "/workspace/" + slug, HttpMethod.DELETE, request, String.class);
    }

    /** 工作区列表（基础设施页 / 监控用） */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> listWorkspaces() {
        HttpEntity<Void> request = new HttpEntity<>(authHeaders());
        Map<String, Object> resp = restTemplate.exchange(
                baseUrl + "/workspaces", HttpMethod.GET, request, Map.class).getBody();
        if (resp == null) {
            return List.of();
        }
        Object ws = resp.get("workspaces");
        return ws instanceof List ? (List<Map<String, Object>>) ws : List.of();
    }

    /**
     * 向量检索（测试功能页用）：只查向量库，不调用大模型
     *
     * @return 命中片段列表，含 text / score / distance / metadata
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> vectorSearch(String slug, String query, int topN, double threshold) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("query", query);
        body.put("topN", topN);
        body.put("scoreThreshold", threshold);

        HttpHeaders headers = authHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        Map<String, Object> resp = restTemplate.postForObject(
                baseUrl + "/workspace/" + slug + "/vector-search", request, Map.class);
        if (resp == null) {
            return List.of();
        }
        Object results = resp.get("results");
        return results instanceof List ? (List<Map<String, Object>>) results : List.of();
    }

    public String baseUrl() {
        return baseUrl;
    }

    public String apiKeyMasked() {
        if (apiKey == null || apiKey.length() < 12) {
            return "****";
        }
        return apiKey.substring(0, 8) + "…" + apiKey.substring(apiKey.length() - 4);
    }
}
