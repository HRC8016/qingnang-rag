package com.hlk.admin;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 青囊智答 - 后台服务启动类
 * 端口 8080，前端通过 vite 代理 /api 访问
 */
@SpringBootApplication
public class HlkApplication {

    public static void main(String[] args) {
        SpringApplication.run(HlkApplication.class, args);
        System.out.println("=========================================");
        System.out.println(" HLK Server started : http://localhost:8080");
        System.out.println("=========================================");
    }
}
