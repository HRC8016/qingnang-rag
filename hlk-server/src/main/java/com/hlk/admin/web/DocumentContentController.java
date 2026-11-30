package com.hlk.admin.web;

import com.hlk.admin.service.DocumentContentService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 问答页引用溯源：GET /api/kb/rag/document?title=xxx&workspace=xxx
 * 只读取知识源文档目录中的原始 txt/md。
 */
@RestController
@RequestMapping("/api/kb/rag")
public class DocumentContentController {

    private final DocumentContentService service;

    public DocumentContentController(DocumentContentService service) {
        this.service = service;
    }

    @GetMapping("/document")
    public ResponseEntity<Map<String, Object>> document(
            @RequestParam String title,
            @RequestParam(required = false) String workspace) {
        try {
            Map<String, Object> result = service.read(title, workspace);
            if (result == null) {
                Map<String, Object> error = new LinkedHashMap<>();
                error.put("message", "未找到原文文件：" + title);
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error);
            }
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("message", e.getMessage());
            return ResponseEntity.badRequest().body(error);
        } catch (IllegalStateException e) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("message", e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
        }
    }
}
