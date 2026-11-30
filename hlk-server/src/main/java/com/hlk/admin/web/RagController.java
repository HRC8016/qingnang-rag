package com.hlk.admin.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hlk.admin.service.RagService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 统一 RAG 问答接口。
 *
 * POST /api/kb/rag/stream
 * body: { "message": "带历史的完整提示词", "query": "当前问题", "slugs": ["..."] }
 *
 * SSE 事件与 AnythingLLM 的 stream-chat 保持兼容：
 *   textResponseChunk  -> 增量文本
 *   finalizeResponseStream -> 最终来源
 */
@RestController
@RequestMapping("/api/kb/rag")
public class RagController {

    private final RagService ragService;
    private final ObjectMapper mapper;
    private final ExecutorService executor = Executors.newCachedThreadPool();

    public RagController(RagService ragService, ObjectMapper mapper) {
        this.ragService = ragService;
        this.mapper = mapper;
    }

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestBody Map<String, Object> body) {
        String message = value(body.get("message"));
        String rawQuery = value(body.get("query"));
        final String query = rawQuery.isBlank() ? message : rawQuery;
        List<String> slugs = stringList(body.get("slugs"));

        SseEmitter emitter = new SseEmitter(300_000L);
        String id = UUID.randomUUID().toString();

        executor.submit(() -> {
            try {
                List<Map<String, Object>> hits = ragService.retrieve(query, slugs);
                if (hits.isEmpty()) {
                    sendChunk(emitter, id, "资料中未提及与这个问题相关的内容。建议换一种问法，或先补充相关知识文档。", false, null);
                    sendFinal(emitter, id, List.of());
                    emitter.complete();
                    return;
                }

                ragService.streamAnswer(
                        query,
                        message,
                        hits,
                        delta -> sendChunk(emitter, id, delta, false, null),
                        sources -> sendFinal(emitter, id, sources)
                );
                emitter.complete();
            } catch (Exception e) {
                try {
                    sendChunk(emitter, id, "回答生成失败：" + safeMessage(e), false, safeMessage(e));
                    sendFinal(emitter, id, List.of());
                    emitter.complete();
                } catch (Exception ignored) {
                    emitter.completeWithError(e);
                }
            }
        });

        return emitter;
    }

    /**
     * 只做检索，不调用模型。用于调试“这次到底召回了哪些资料”。
     */
    @PostMapping("/retrieve")
    public Map<String, Object> retrieve(@RequestBody Map<String, Object> body) {
        String query = value(body.get("query"));
        if (query.isBlank()) {
            query = value(body.get("message"));
        }
        List<String> slugs = stringList(body.get("slugs"));
        List<Map<String, Object>> hits = ragService.retrieve(query, slugs);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("query", query);
        result.put("hits", hits);
        result.put("count", hits.size());
        return result;
    }

    private void sendChunk(SseEmitter emitter, String id, String text, boolean close, String error) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("id", id);
        event.put("type", "textResponseChunk");
        event.put("textResponse", text == null ? "" : text);
        event.put("sources", List.of());
        event.put("close", close);
        event.put("error", error);
        if (error != null) {
            event.put("errorMessage", error);
        }
        send(emitter, event);
    }

    private void sendFinal(SseEmitter emitter, String id, List<Map<String, Object>> sources) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("id", id);
        event.put("type", "finalizeResponseStream");
        event.put("textResponse", "");
        event.put("sources", sources == null ? List.of() : sources);
        event.put("close", true);
        event.put("error", null);
        send(emitter, event);
    }

    private void send(SseEmitter emitter, Map<String, Object> event) {
        try {
            emitter.send(SseEmitter.event().data(mapper.writeValueAsString(event)));
        } catch (IOException e) {
            throw new IllegalStateException("SSE 连接已断开", e);
        }
    }

    private List<String> stringList(Object raw) {
        List<String> list = new ArrayList<>();
        if (raw instanceof List<?> items) {
            for (Object item : items) {
                if (item != null && !String.valueOf(item).isBlank()) {
                    list.add(String.valueOf(item));
                }
            }
        }
        return list;
    }

    private String value(Object raw) {
        return raw == null ? "" : String.valueOf(raw).trim();
    }

    private String safeMessage(Throwable e) {
        String msg = e.getMessage();
        return msg == null || msg.isBlank() ? e.getClass().getSimpleName() : msg;
    }
}
