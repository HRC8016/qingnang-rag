package com.hlk.admin.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 单页应用兜底：/ 与 /hlk/** 都返回管理后台 index.html，
 * 由 Vue Router 客户端接管。仅在配置了 hlk.ui.admin-dir 时生效。
 */
@Controller
public class SpaController {

    @Value("${hlk.ui.admin-dir:}")
    private String adminDir;

    @GetMapping({"/", "/login", "/hlk", "/hlk/**"})
    public ResponseEntity<Resource> adminIndex() {
        if (adminDir == null || adminDir.isBlank()) {
            return ResponseEntity.notFound().build();
        }
        Path index = Paths.get(adminDir).toAbsolutePath().normalize().resolve("index.html");
        if (!Files.isRegularFile(index)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_HTML)
                .body(new FileSystemResource(index));
    }

    @GetMapping("/chat")
    public ResponseEntity<Void> chatIndex() {
        return ResponseEntity.status(302).header("Location", "/chat/index.html").build();
    }
}
