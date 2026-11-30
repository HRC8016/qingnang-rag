package com.hlk.admin.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 生产部署模式下的静态资源：
 * - 管理后台 dist 目录映射到 /assets/**（index.html 由 SpaController 兜底）
 * - 问答页目录映射到 /chat/**
 * 两个目录都可为空，为空时不影响开发模式（Vite 5100）。
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Value("${hlk.ui.admin-dir:}")
    private String adminDir;

    @Value("${hlk.ui.chat-dir:}")
    private String chatDir;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String admin = normalize(adminDir);
        if (!admin.isEmpty()) {
            registry.addResourceHandler("/assets/**", "/favicon.ico")
                    .addResourceLocations("file:" + admin + "/assets/", "file:" + admin + "/");
        }
        String chat = normalize(chatDir);
        if (!chat.isEmpty()) {
            registry.addResourceHandler("/chat/**")
                    .addResourceLocations("file:" + chat + "/");
        }
    }

    private String normalize(String dir) {
        if (dir == null || dir.isBlank()) {
            return "";
        }
        Path path = Paths.get(dir).toAbsolutePath().normalize();
        return path.toString().replace('\\', '/');
    }
}
