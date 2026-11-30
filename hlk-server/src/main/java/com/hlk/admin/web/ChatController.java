package com.hlk.admin.web;

import com.hlk.admin.repo.ChatRepository;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 问答历史会话接口（前缀 /api/kb/chat）
 *  GET    /sessions                 会话列表（keyword 可搜索）
 *  POST   /sessions                 新建会话
 *  PUT    /sessions/{id}            重命名
 *  DELETE /sessions/{id}            删除会话
 *  DELETE /sessions                 清空全部
 *  GET    /sessions/{id}/messages   会话消息
 *  POST   /sessions/{id}/messages   追加消息
 */
@RestController
@RequestMapping("/api/kb/chat")
public class ChatController {

    private final ChatRepository repo;

    public ChatController(ChatRepository repo) {
        this.repo = repo;
    }

    @GetMapping("/sessions")
    public List<Map<String, Object>> sessions(@RequestParam(required = false) String keyword) {
        return repo.listSessions(keyword);
    }

    @PostMapping("/sessions")
    public Map<String, Object> create(@RequestBody(required = false) Map<String, String> body) {
        String title = body == null ? null : body.get("title");
        long id = repo.createSession(title);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("id", id);
        res.put("title", title == null || title.isBlank() ? "新对话" : title.trim());
        res.put("msgCount", 0);
        return res;
    }

    @PutMapping("/sessions/{id}")
    public Map<String, Object> rename(@PathVariable long id, @RequestBody Map<String, String> body) {
        Map<String, Object> res = new LinkedHashMap<>();
        String title = body == null ? null : body.get("title");
        if (title == null || title.isBlank()) {
            res.put("success", false);
            res.put("message", "标题不能为空");
            return res;
        }
        repo.renameSession(id, title.trim());
        res.put("success", true);
        return res;
    }

    @DeleteMapping("/sessions/{id}")
    public Map<String, Object> delete(@PathVariable long id) {
        repo.deleteSession(id);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        return res;
    }

    @DeleteMapping("/sessions")
    public Map<String, Object> clearAll() {
        repo.clearAll();
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        return res;
    }

    @GetMapping("/sessions/{id}/messages")
    public List<Map<String, Object>> messages(@PathVariable long id) {
        return repo.messages(id);
    }

    @PostMapping("/sessions/{id}/messages")
    public Map<String, Object> append(@PathVariable long id,
                                      @RequestBody Map<String, Object> body) {
        String role = body == null ? null : stringValue(body.get("role"));
        String content = body == null ? null : stringValue(body.get("content"));
        String imageData = body == null ? null : stringValue(body.get("imageData"));
        String imageName = body == null ? null : stringValue(body.get("imageName"));
        Object sources = body == null ? null : body.get("sources");
        Map<String, Object> res = new LinkedHashMap<>();

        content = content == null ? "" : content;
        if ((content.isBlank() && (imageData == null || imageData.isBlank())) || role == null || role.isBlank()) {
            res.put("success", false);
            res.put("message", "role 不能为空，content 与 imageData 至少有一个");
            return res;
        }
        if (imageData != null && imageData.length() > 4_000_000) {
            res.put("success", false);
            res.put("message", "图片缩略图过大，请重新上传");
            return res;
        }
        if (imageName != null && imageName.length() > 160) {
            imageName = imageName.substring(0, 160);
        }

        String sourcesJson = null;
        if (sources != null) {
            try {
                sourcesJson = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(sources);
            } catch (Exception e) {
                sourcesJson = null;
            }
        }
        repo.appendMessage(id, role, content, sourcesJson, imageData, imageName);
        res.put("success", true);
        return res;
    }

    private String stringValue(Object raw) {
        return raw == null ? null : String.valueOf(raw).trim();
    }
}
