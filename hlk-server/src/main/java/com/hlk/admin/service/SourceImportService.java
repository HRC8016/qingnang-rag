package com.hlk.admin.service;

import com.hlk.admin.client.AnythingLlmClient;
import com.hlk.admin.repo.KbRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

/**
 * 部署初始化：把「知识库源文档」目录里的 127 篇源文件，按台账逐篇上传到
 * AnythingLLM 并挂到对应工作区生成向量。
 *
 * 使用场景：
 * - 一键部署包首次安装（同学的机器上 AnythingLLM 工作区是空的）
 * - 重装 AnythingLLM 后恢复知识库
 */
@Service
public class SourceImportService {

    private static final SimpleDateFormat TS = new SimpleDateFormat("HH:mm:ss");

    private final KbRepository repo;
    private final AnythingLlmClient llm;

    @Value("${hlk.document-root}")
    private String docRoot;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile Map<String, Object> state = blankState();

    public SourceImportService(KbRepository repo, AnythingLlmClient llm) {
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
        s.put("failed", 0);
        s.put("skipped", 0);
        s.put("messages", new ArrayList<String>());
        s.put("startedAt", null);
        s.put("finishedAt", null);
        return s;
    }

    public synchronized Map<String, Object> start() {
        if (!running.compareAndSet(false, true)) {
            throw new IllegalStateException("源文档导入正在进行中，请等待完成");
        }
        state = blankState();
        state.put("running", true);
        state.put("startedAt", TS.format(new Date()));
        new Thread(this::execute, "source-import").start();
        return state;
    }

    public Map<String, Object> status() {
        return state;
    }

    @SuppressWarnings("unchecked")
    private void execute() {
        List<String> messages = new ArrayList<>();
        int done = 0, indexed = 0, failed = 0, skipped = 0;
        try {
            List<Map<String, Object>> docs = repo.listAllDocuments();
            List<Map<String, Object>> sources = repo.listSources();
            Map<Integer, String> slugBySource = new LinkedHashMap<>();
            for (Map<String, Object> s : sources) {
                slugBySource.put(((Number) s.get("id")).intValue(), String.valueOf(s.get("slug")));
            }
            state.put("total", docs.size());

            // 目录索引：文件名 -> 候选路径（按知识源优先）
            Map<String, List<Path>> fileIndex = indexFiles();

            for (Map<String, Object> doc : docs) {
                long docId = ((Number) doc.get("id")).longValue();
                int sourceId = ((Number) doc.get("sourceId")).intValue();
                String title = String.valueOf(doc.get("title"));
                String slug = slugBySource.get(sourceId);
                state.put("current", title);

                if (slug == null || slug.isBlank()) {
                    failed++;
                    messages.add(TS.format(new Date()) + "  跳过（知识源无 slug）：" + title);
                    done++;
                    state.put("done", done);
                    state.put("percent", docs.isEmpty() ? 100 : Math.min(100, done * 100 / docs.size()));
                    state.put("failed", failed);
                    if (messages.size() > 60) {
                        messages = new ArrayList<>(messages.subList(messages.size() - 60, messages.size()));
                    }
                    state.put("messages", new ArrayList<>(messages));
                    continue;
                }
                String previousPath = doc.get("docpath") == null ? "" : String.valueOf(doc.get("docpath"));
                String previousStatus = doc.get("docStatus") == null ? "" : String.valueOf(doc.get("docStatus"));
                if ("同步成功".equals(previousStatus) && !previousPath.isBlank()) {
                    skipped++;
                    done++;
                    state.put("done", done);
                    state.put("percent", docs.isEmpty() ? 100 : Math.min(100, done * 100 / docs.size()));
                    state.put("skipped", skipped);
                    messages.add(TS.format(new Date()) + "  - 已导入，跳过：" + title);
                    if (messages.size() > 60) {
                        messages = new ArrayList<>(messages.subList(messages.size() - 60, messages.size()));
                    }
                    state.put("messages", new ArrayList<>(messages));
                    continue;
                }
                List<Path> candidates = fileIndex.getOrDefault(title, List.of());
                if (candidates.isEmpty()) {
                    failed++;
                    messages.add(TS.format(new Date()) + "  源文件不存在：" + title);
                    done++;
                    state.put("done", done);
                    state.put("percent", docs.isEmpty() ? 100 : Math.min(100, done * 100 / docs.size()));
                    state.put("failed", failed);
                    if (messages.size() > 60) {
                        messages = new ArrayList<>(messages.subList(messages.size() - 60, messages.size()));
                    }
                    state.put("messages", new ArrayList<>(messages));
                    continue;
                }
                Path file = choose(candidates, sourceId);
                try {
                    byte[] bytes = Files.readAllBytes(file);
                    Map<String, Object> uploaded = llm.upload(bytes, file.getFileName().toString());
                    String location = String.valueOf(uploaded.get("location"));
                    int idx = Math.max(location.lastIndexOf('\\'), location.lastIndexOf('/'));
                    String fileName = idx >= 0 ? location.substring(idx + 1) : location;
                    String docpath = "custom-documents/" + fileName;
                    llm.attachToWorkspace(slug, docpath);
                    repo.markDocSynced(docId, docpath);
                    Object remoteId = uploaded.get("id");
                    if (remoteId != null) {
                        repo.updateRemoteDocId(docId, String.valueOf(remoteId));
                    }
                    indexed++;
                    messages.add(TS.format(new Date()) + "  ✓ " + title);
                } catch (Exception e) {
                    failed++;
                    messages.add(TS.format(new Date()) + "  ✗ " + title + "：" + e.getMessage());
                }

                done++;
                state.put("done", done);
                state.put("percent", docs.isEmpty() ? 100 : Math.min(100, done * 100 / docs.size()));
                state.put("indexed", indexed);
                state.put("failed", failed);
                state.put("skipped", skipped);
                if (messages.size() > 60) {
                    messages = new ArrayList<>(messages.subList(messages.size() - 60, messages.size()));
                }
                state.put("messages", new ArrayList<>(messages));
            }

            repo.refreshSourceDocCount();
            state.put("percent", 100);
            messages.add(TS.format(new Date()) + "  导入完成：成功 " + indexed + " 篇，跳过 " + skipped + " 篇，失败 " + failed + " 篇");
            repo.insertLog(null, "IMPORT_SOURCE", failed == 0 ? "SUCCESS" : "PARTIAL",
                    "导入源文档 " + indexed + " 篇，跳过 " + skipped + " 篇，失败 " + failed + " 篇");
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

    /** 递归索引源文档目录，文件名 -> 路径列表 */
    private Map<String, List<Path>> indexFiles() throws IOException {
        Map<String, List<Path>> index = new LinkedHashMap<>();
        Path base = Paths.get(docRoot).toAbsolutePath().normalize();
        if (!Files.isDirectory(base)) {
            return index;
        }
        try (Stream<Path> stream = Files.walk(base, 4)) {
            stream.filter(Files::isRegularFile).forEach(p -> {
                String name = p.getFileName().toString();
                index.computeIfAbsent(name, k -> new ArrayList<>()).add(p);
            });
        }
        return index;
    }

    /** 同名文件优先取对应知识源文件夹（高血压/糖尿病/冠心病/通用） */
    private Path choose(List<Path> candidates, int sourceId) {
        String folder = switch (sourceId) {
            case 2 -> "高血压";
            case 3 -> "糖尿病";
            case 4 -> "冠心病";
            default -> "通用";
        };
        for (Path p : candidates) {
            if (p.getParent() != null && p.getParent().getFileName().toString().equals(folder)) {
                return p;
            }
        }
        return candidates.get(0);
    }
}
