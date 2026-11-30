package com.hlk.admin.service;

import com.hlk.admin.client.AnythingLlmClient;
import com.hlk.admin.repo.KbRepository;
import org.springframework.stereotype.Service;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 初始化同步（AnythingLLM 知识库）：遍历所有知识源，对 AnythingLLM 中已挂载的文档
 * 1) 批量重建向量索引
 * 2) 与 MySQL 台账对账（已有则置为已索引，缺则补台账）
 * 全过程进度写入内存，前端轮询 /documents/init-sync/status 展示
 */
@Service
public class InitSyncService {

    private static final Pattern TITLE_PATTERN = Pattern.compile("\"title\":\"(.*?)\"");
    private static final SimpleDateFormat TS = new SimpleDateFormat("HH:mm:ss");

    private final KbRepository repo;
    private final AnythingLlmClient llm;
    private final AtomicBoolean running = new AtomicBoolean(false);

    private volatile Map<String, Object> state = blankState();

    public InitSyncService(KbRepository repo, AnythingLlmClient llm) {
        this.repo = repo;
        this.llm = llm;
    }

    private Map<String, Object> blankState() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("running", false);
        s.put("total", 0);
        s.put("done", 0);
        s.put("percent", 0);
        s.put("current", "");
        s.put("indexed", 0);
        s.put("added", 0);
        s.put("failed", 0);
        s.put("messages", new ArrayList<String>());
        s.put("startedAt", null);
        s.put("finishedAt", null);
        return s;
    }

    /** 启动同步任务 */
    public synchronized Map<String, Object> start() {
        if (!running.compareAndSet(false, true)) {
            throw new IllegalStateException("同步任务正在进行中，请等待完成");
        }
        state = blankState();
        state.put("running", true);
        state.put("startedAt", TS.format(new Date()));
        new Thread(this::execute, "init-sync").start();
        return state;
    }

    public Map<String, Object> status() {
        return state;
    }

    public boolean isRunning() {
        return running.get();
    }

    @SuppressWarnings("unchecked")
    private void execute() {
        List<String> messages = new ArrayList<>();
        int total;
        int done = 0, indexed = 0, added = 0, failed = 0;
        try {
            List<Map<String, Object>> sources = repo.listSources();
            total = Math.max(sources.size(), 1);
            state.put("total", sources.size());

            for (Map<String, Object> source : sources) {
                String name = String.valueOf(source.get("name"));
                String slug = String.valueOf(source.get("slug"));
                int sourceId = ((Number) source.get("id")).intValue();
                state.put("current", name);
                messages.add(TS.format(new Date()) + "  开始同步：" + name);

                try {
                    List<Map<String, Object>> docs = llm.workspaceDocuments(slug);
                    List<String> docpaths = new ArrayList<>();
                    for (Map<String, Object> d : docs) {
                        Object p = d.get("docpath");
                        if (p != null && !String.valueOf(p).isBlank()) {
                            docpaths.add(String.valueOf(p));
                        }
                    }
                    messages.add(TS.format(new Date()) + "  " + name + "：知识库现有 "
                            + docpaths.size() + " 份文档");

                    // 台账对账：知识库里的文档逐条核对
                    for (Map<String, Object> d : docs) {
                        String docpath = d.get("docpath") == null ? "" : String.valueOf(d.get("docpath"));
                        String title = resolveTitle(d);
                        if (docpath.isBlank()) {
                            continue;
                        }
                        Map<String, Object> byDocpath = repo.findDocByDocpath(docpath);
                        if (byDocpath != null) {
                            repo.markDocSynced(((Number) byDocpath.get("id")).longValue(), docpath);
                            indexed++;
                            continue;
                        }
                        Map<String, Object> byTitle = repo.findDocByTitle(sourceId, title);
                        if (byTitle != null) {
                            repo.markDocSynced(((Number) byTitle.get("id")).longValue(), docpath);
                            indexed++;
                        } else {
                            String type = title.contains(".")
                                    ? title.substring(title.lastIndexOf('.') + 1).toLowerCase()
                                    : "txt";
                            repo.insertDocument(sourceId, String.valueOf(d.get("docId")),
                                    title, type, 0.0, "同步成功", "已索引", docpath);
                            added++;
                        }
                    }

                    // 补挂：台账里有 docpath、但知识库里没有的文档（只补缺失，不重复挂载）
                    List<String> missing = repo.docpathsNotIn(sourceId, docpaths);
                    if (!missing.isEmpty()) {
                        llm.attachToWorkspace(slug, missing);
                        messages.add(TS.format(new Date()) + "  " + name + "：补挂缺失文档 "
                                + missing.size() + " 份");
                    }

                    messages.add(TS.format(new Date()) + "  " + name + "：对账完成，已索引 "
                            + docpaths.size() + " 份");
                    repo.insertLog(null, "INIT_SYNC", "SUCCESS",
                            name + " 对账 " + docpaths.size() + " 份，补挂 " + missing.size() + " 份");
                } catch (Exception e) {
                    failed++;
                    messages.add(TS.format(new Date()) + "  " + name + " 同步失败：" + e.getMessage());
                    repo.insertLog(null, "INIT_SYNC", "FAILED", name + " 失败：" + e.getMessage());
                }

                done++;
                state.put("done", done);
                state.put("percent", Math.min(100, done * 100 / total));
                state.put("indexed", indexed);
                state.put("added", added);
                state.put("failed", failed);
                state.put("messages", new ArrayList<>(messages));
            }

            state.put("percent", 100);
            messages.add(TS.format(new Date()) + "  全部完成：索引/对账 " + indexed
                    + " 份，新增台账 " + added + " 条，失败 " + failed + " 个知识源");
            repo.refreshSourceDocCount();
        } catch (Exception e) {
            messages.add("任务异常：" + e.getMessage());
            state.put("failed", 1);
        } finally {
            state.put("messages", new ArrayList<>(messages));
            state.put("running", false);
            state.put("current", "");
            state.put("finishedAt", TS.format(new Date()));
            running.set(false);
        }
    }

    @SuppressWarnings("unchecked")
    private String resolveTitle(Map<String, Object> doc) {
        Object meta = doc.get("metadata");
        if (meta != null) {
            Matcher m = TITLE_PATTERN.matcher(String.valueOf(meta));
            if (m.find()) {
                return m.group(1);
            }
        }
        Object filename = doc.get("filename");
        return filename == null ? "未命名文档" : String.valueOf(filename);
    }
}
