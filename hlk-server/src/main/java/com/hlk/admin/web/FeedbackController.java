package com.hlk.admin.web;

import com.hlk.admin.repo.FeedbackRepository;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 问答反馈接口。
 * POST /api/kb/feedback                 问答页公开提交（白名单）
 * GET  /api/kb/feedback?rating=&status=  后台查看（需登录）
 * GET  /api/kb/feedback/stats           后台统计（需登录）
 * PUT  /api/kb/feedback/{id}/handle     标记已处理（需登录）
 */
@RestController
@RequestMapping("/api/kb/feedback")
public class FeedbackController {

    private final FeedbackRepository repo;

    public FeedbackController(FeedbackRepository repo) {
        this.repo = repo;
    }

    @PostMapping
    public Map<String, Object> submit(@RequestBody Map<String, Object> body) {
        String question = str(body.get("question"));
        String answer = str(body.get("answer"));
        String rating = str(body.get("rating"));
        String reason = str(body.get("reason"));
        if (question.isBlank()) {
            throw new IllegalArgumentException("问题不能为空");
        }
        if (question.length() > 2000) {
            question = question.substring(0, 2000);
        }
        if (answer.length() > 20000) {
            answer = answer.substring(0, 20000);
        }
        if (!"helpful".equals(rating) && !"not_helpful".equals(rating)) {
            throw new IllegalArgumentException("反馈类型不合法");
        }
        if (reason.length() > 500) {
            reason = reason.substring(0, 500);
        }

        Long sessionId = null;
        Object sid = body.get("sessionId");
        if (sid instanceof Number) {
            sessionId = ((Number) sid).longValue();
        } else if (sid != null && !String.valueOf(sid).isBlank()) {
            try {
                sessionId = Long.parseLong(String.valueOf(sid));
            } catch (NumberFormatException ignored) {
                sessionId = null;
            }
        }

        long id = repo.insert(sessionId, question, answer, rating, reason, body.get("sources"));
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("id", id);
        return res;
    }

    @GetMapping
    public List<Map<String, Object>> list(
            @RequestParam(required = false) String rating,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "100") int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        return repo.list(rating, status, safeLimit);
    }

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        return repo.stats();
    }

    @PutMapping("/{id}/handle")
    public Map<String, Object> handle(@PathVariable long id) {
        int updated = repo.handle(id);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", updated > 0);
        return res;
    }

    private String str(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }
}
