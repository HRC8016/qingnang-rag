package com.hlk.admin.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 引用原文定位：按文档标题在「知识库源文档」目录中找原始 txt/md 文件。
 * 只允许读取配置根目录下的普通文件，不接受路径分隔符，避免目录穿越。
 */
@Service
public class DocumentContentService {

    private static final long MAX_BYTES = 2L * 1024 * 1024;

    @Value("${hlk.document-root}")
    private String root;

    public Map<String, Object> read(String title, String workspace) {
        String name = title == null ? "" : title.trim();
        if (name.isEmpty() || name.contains("/") || name.contains("\\") || name.contains("..")) {
            throw new IllegalArgumentException("文档标题不合法");
        }

        Path base = Paths.get(root).toAbsolutePath().normalize();
        if (!Files.isDirectory(base)) {
            throw new IllegalStateException("知识库源文档目录不存在：" + base);
        }

        List<Path> candidates;
        try (Stream<Path> stream = Files.walk(base, 6)) {
            candidates = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().equals(name))
                    .filter(p -> {
                        String f = p.getFileName().toString().toLowerCase();
                        return f.endsWith(".txt") || f.endsWith(".md");
                    })
                    .filter(p -> {
                        try {
                            return Files.size(p) <= MAX_BYTES;
                        } catch (IOException e) {
                            return false;
                        }
                    })
                    .sorted(Comparator.comparing(Path::toString))
                    .collect(Collectors.toList());
        } catch (IOException e) {
            throw new IllegalStateException("读取知识库源文档失败：" + e.getMessage(), e);
        }

        if (candidates.isEmpty()) {
            return null;
        }

        Path chosen = chooseByWorkspace(candidates, workspace);
        String content;
        try {
            content = Files.readString(chosen, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("读取原文失败：" + e.getMessage(), e);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("title", name);
        result.put("workspace", workspace == null ? "" : workspace);
        result.put("fileName", chosen.getFileName().toString());
        result.put("relativePath", base.relativize(chosen).toString().replace('\\', '/'));
        result.put("content", content);
        result.put("length", content.length());
        return result;
    }

    private Path chooseByWorkspace(List<Path> candidates, String workspace) {
        String ws = workspace == null ? "" : workspace;
        String folder = null;
        if (ws.contains("高血压")) folder = "高血压";
        else if (ws.contains("糖尿病")) folder = "糖尿病";
        else if (ws.contains("冠心病")) folder = "冠心病";
        else if (ws.contains("我的工作区")) folder = "通用";

        if (folder != null) {
            final String target = folder;
            return candidates.stream()
                    .filter(p -> p.getParent() != null && p.getParent().getFileName().toString().equals(target))
                    .findFirst()
                    .orElse(candidates.get(0));
        }
        return candidates.get(0);
    }
}
