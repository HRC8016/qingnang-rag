package com.hlk.admin.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 兜底异常处理：把裸 500 换成前端能直接展示的中文提示。
 *
 * 最常见的场景是本机 MySQL 服务（mysql80）没启动，
 * 此时所有查库接口都会抛 DataAccessResourceFailureException，
 * 前端只会显示 “Request failed with status code 500”，看不出原因。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler({DataAccessException.class, SQLException.class})
    public ResponseEntity<Map<String, Object>> handleDatabase(Exception e) {
        log.error("数据库访问异常：{}", e.getMessage(), e);
        return body(HttpStatus.INTERNAL_SERVER_ERROR,
                "数据库连接失败：请先启动本机 MySQL 服务（服务名 mysql80，端口 3306），然后刷新页面重试");
    }

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(Exception e) {
        return body(HttpStatus.NOT_FOUND, "接口或资源不存在");
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleResponseStatus(ResponseStatusException e) {
        String message = e.getReason() == null || e.getReason().isBlank()
                ? "请求失败（" + e.getStatusCode().value() + "）"
                : e.getReason();
        return body(HttpStatus.valueOf(e.getStatusCode().value()), message);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleOther(Exception e) {
        log.error("未处理异常：{}", e.getMessage(), e);
        String detail = e.getMessage();
        if (detail == null || detail.isBlank()) {
            detail = e.getClass().getSimpleName();
        }
        return body(HttpStatus.INTERNAL_SERVER_ERROR, "服务器内部错误：" + detail);
    }

    private ResponseEntity<Map<String, Object>> body(HttpStatus status, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", status.value());
        body.put("message", message);
        return ResponseEntity.status(status).body(body);
    }
}
