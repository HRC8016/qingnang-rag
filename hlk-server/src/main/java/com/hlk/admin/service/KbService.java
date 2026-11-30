package com.hlk.admin.service;

import com.hlk.admin.client.AnythingLlmClient;
import com.hlk.admin.repo.KbRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 业务层：文档同步 / 上传 / 删除等操作的事务边界
 */
@Service
public class KbService {

    private final KbRepository repo;
    private final AnythingLlmClient llm;

    public KbService(KbRepository repo, AnythingLlmClient llm) {
        this.repo = repo;
        this.llm = llm;
    }

    public Map<String, Object> pageDocuments(String name, String docStatus, String indexStatus,
                                            Integer sourceId, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 200);
        List<Map<String, Object>> rows = repo.pageDocuments(
                name, docStatus, indexStatus, sourceId, (safePage - 1) * safeSize, safeSize);
        long total = repo.countDocuments(name, docStatus, indexStatus, sourceId);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", total);
        result.put("page", safePage);
        result.put("size", safeSize);
        result.put("rows", rows);
        return result;
    }

    /**
     * 上传文档：AnythingLLM 上传 -> 挂到工作区生成向量 -> 写台账
     */
    @Transactional
    public Map<String, Object> upload(MultipartFile file, Integer sourceId) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("上传文件为空");
        }
        if (sourceId == null) {
            throw new IllegalArgumentException("请选择知识源");
        }
        Map<String, Object> source = repo.findSource(sourceId);
        if (source == null) {
            throw new IllegalArgumentException("知识源不存在：" + sourceId);
        }
        String slug = String.valueOf(source.get("slug"));
        String original = file.getOriginalFilename() == null ? "未命名文档" : file.getOriginalFilename();
        byte[] bytes = file.getBytes();

        // 1. 上传到 AnythingLLM
        Map<String, Object> doc = llm.upload(bytes, original);
        String docId = String.valueOf(doc.get("id"));
        String location = String.valueOf(doc.get("location"));
        String fileName = location;
        int idx = Math.max(location.lastIndexOf('\\'), location.lastIndexOf('/'));
        if (idx >= 0) {
            fileName = location.substring(idx + 1);
        }
        String docpath = "custom-documents/" + fileName;

        // 2. 挂到工作区并生成向量
        llm.attachToWorkspace(slug, docpath);

        // 3. 写台账
        String fileType = original.contains(".")
                ? original.substring(original.lastIndexOf('.') + 1).toLowerCase()
                : "txt";
        double sizeKb = Math.round(bytes.length / 1024.0 * 100.0) / 100.0;

        repo.insertDocument(sourceId, docId, original, fileType, sizeKb,
                "同步成功", "已索引", docpath);
        repo.insertLog(null, "UPLOAD", "SUCCESS", "上传并同步：" + original);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("title", original);
        result.put("docId", docId);
        result.put("docpath", docpath);
        result.put("sizeKb", sizeKb);
        return result;
    }

    /** 单个文档同步：状态置为「同步成功 / 已索引」并写日志 */    @Transactional
    public Map<String, Object> sync(Long id) {
        repo.updateSync(id, "同步成功", "已索引");
        repo.insertLog(id, "SYNC", "SUCCESS", "手动同步成功");
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", id);
        r.put("docStatus", "同步成功");
        r.put("indexStatus", "已索引");
        return r;
    }

    /** 批量同步 */
    @Transactional
    public Map<String, Object> batchSync(List<Long> ids) {
        int n = 0;
        if (ids != null) {
            for (Long id : ids) {
                if (id == null) continue;
                repo.updateSync(id, "同步成功", "已索引");
                repo.insertLog(id, "BATCH_SYNC", "SUCCESS", "批量同步成功");
                n++;
            }
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("count", n);
        return r;
    }

    @Transactional
    public Map<String, Object> delete(Long id) {
        repo.deleteDocument(id);
        repo.insertLog(id, "DELETE", "SUCCESS", "删除文档");
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", id);
        return r;
    }

    @Transactional
    public Map<String, Object> batchDelete(List<Long> ids) {
        int n = 0;
        if (ids != null) {
            for (Long id : ids) {
                if (id == null) continue;
                repo.deleteDocument(id);
                repo.insertLog(id, "DELETE", "SUCCESS", "批量删除");
                n++;
            }
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("count", n);
        return r;
    }
}
