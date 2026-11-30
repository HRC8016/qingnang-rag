package com.hlk.admin.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hlk.admin.service.RagService;
import com.hlk.admin.service.VisionService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 图片问答接口。
 *
 * 流程（先识别，再检索，最后才生成）：
 * 1. 本地视觉模型识别图片，返回 OCR / 客观描述 / 检索短句；
 * 2. 非医学图片：直接返回固定安全话术，不检索、不生成；
 * 3. 医学图片：用识别出的检索短句检索知识库，并加更严格的相似度门槛；
 * 4. 知识库没有命中：直接返回“知识库未找到匹配资料”，不调用生成模型；
 * 5. 有命中：带着图片识别结果和检索资料，让文本模型只依据资料生成答案。
 *
 * SSE 事件：
 *   imageAnalysis         -> 图片识别结果（前端展示识别卡片）
 *   textResponseChunk     -> 增量文本
 *   finalizeResponseStream-> 来源列表
 */
@RestController
@RequestMapping("/api/kb/rag")
public class ImageRagController {

    private static final int MAX_IMAGE_BYTES = 8 * 1024 * 1024;

    private final RagService ragService;
    private final VisionService visionService;
    private final ObjectMapper mapper;
    private final ExecutorService executor = Executors.newCachedThreadPool();

    public ImageRagController(RagService ragService, VisionService visionService, ObjectMapper mapper) {
        this.ragService = ragService;
        this.visionService = visionService;
        this.mapper = mapper;
    }

    @PostMapping(value = "/image-stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter imageStream(@RequestBody Map<String, Object> body) {
        String imageDataUrl = value(body.get("image"));
        String question = value(body.get("question"));
        String message = value(body.get("message"));
        List<String> slugs = stringList(body.get("slugs"));

        SseEmitter emitter = new SseEmitter(300_000L);
        String id = UUID.randomUUID().toString();

        executor.submit(() -> {
            try {
                ImagePayload image = decodeImage(imageDataUrl);
                Map<String, Object> analysis = visionService.analyze(image.bytes(), image.mime(), question);
                sendImageAnalysis(emitter, id, analysis);

                String searchQuery = value(analysis.get("searchQuery"));
                boolean canUseKb = Boolean.TRUE.equals(analysis.get("canUseKb"))
                        && Boolean.TRUE.equals(analysis.get("medicalImage"))
                        && !searchQuery.isBlank();

                if (!canUseKb) {
                    String reply = unsearchableReply(analysis);
                    sendChunk(emitter, id, reply, false, null);
                    sendFinal(emitter, id, List.of());
                    emitter.complete();
                    return;
                }

                List<Map<String, Object>> hits = ragService.retrieveForImage(
                        searchQuery, slugs, stringList(analysis.get("searchTerms")));
                if (hits.isEmpty()) {
                    String reply = noKnowledgeReply(analysis, searchQuery);
                    sendChunk(emitter, id, reply, false, null);
                    sendFinal(emitter, id, List.of());
                    emitter.complete();
                    return;
                }

                String userQuestion = question.isBlank()
                        ? "请说明图片中可见的客观信息，并仅依据知识库资料回答。"
                        : question;
                String contextMessage = message.isBlank() ? userQuestion : message;
                ragService.streamImageAnswer(
                        userQuestion,
                        contextMessage,
                        hits,
                        analysis,
                        delta -> sendChunk(emitter, id, delta, false, null),
                        sources -> sendFinal(emitter, id, sources)
                );
                emitter.complete();
            } catch (Exception e) {
                try {
                    // 图片链路即使识别失败，也返回一条普通可读消息，不把底层异常抛成前端的“回答失败”。
                    Map<String, Object> fallback = new LinkedHashMap<>();
                    fallback.put("imageType", "其他");
                    fallback.put("medicalImage", false);
                    fallback.put("canUseKb", false);
                    fallback.put("visibleText", "");
                    fallback.put("visualFindings", "");
                    fallback.put("searchTerms", List.of());
                    fallback.put("searchQuery", "");
                    fallback.put("confidence", "low");
                    fallback.put("safetyFlag", "none");
                    fallback.put("parseError", true);
                    sendImageAnalysis(emitter, id, fallback);
                    sendChunk(emitter, id, unsearchableReply(fallback), false, null);
                    sendFinal(emitter, id, List.of());
                    emitter.complete();
                } catch (Exception ignored) {
                    emitter.completeWithError(e);
                }
            }
        });

        return emitter;
    }

    private void sendImageAnalysis(SseEmitter emitter, String id, Map<String, Object> analysis) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("id", id);
        event.put("type", "imageAnalysis");
        event.put("imageType", analysis.getOrDefault("imageType", "其他"));
        event.put("medicalImage", analysis.getOrDefault("medicalImage", false));
        event.put("canUseKb", analysis.getOrDefault("canUseKb", false));
        event.put("visibleText", analysis.getOrDefault("visibleText", ""));
        event.put("visualFindings", analysis.getOrDefault("visualFindings", ""));
        event.put("searchTerms", analysis.getOrDefault("searchTerms", List.of()));
        event.put("searchQuery", analysis.getOrDefault("searchQuery", ""));
        event.put("confidence", analysis.getOrDefault("confidence", "low"));
        event.put("safetyFlag", analysis.getOrDefault("safetyFlag", "none"));
        event.put("summary", analysisSummary(analysis));
        send(emitter, event);
    }

    private String analysisSummary(Map<String, Object> analysis) {
        String type = value(analysis.get("imageType"));
        boolean canUseKb = Boolean.TRUE.equals(analysis.get("canUseKb"));
        boolean medical = Boolean.TRUE.equals(analysis.get("medicalImage"));
        if (Boolean.TRUE.equals(analysis.get("parseError"))) {
            return "图片描述暂时不可用，请稍后重试";
        }
        if (!medical) {
            return "普通图片 · 仅做客观描述";
        }
        String status = canUseKb ? "已形成知识库检索词" : "未形成可检索的医学问题";
        return "识别为「" + (type.isBlank() ? "其他" : type) + "」 · " + status;
    }

    /**
     * 非医学 / 无法形成检索词的图片：固定安全话术，不调用生成模型。
     */
    private String unsearchableReply(Map<String, Object> analysis) {
        String type = value(analysis.get("imageType"));
        boolean medical = Boolean.TRUE.equals(analysis.get("medicalImage"));
        String safety = safetyPrefix(analysis);
        if (Boolean.TRUE.equals(analysis.get("parseError"))) {
            return safety + "这张图片已经收到，但图片描述服务这次没有返回稳定的结果。请稍等几秒再重新上传一次。\n\n"
                    + "如果多次出现，请确认本地 Ollama 正常运行，或换一张更清晰的图片。";
        }
        if (medical) {
            return safety + "这张图片被识别为「" + type + "」，但没有形成可用于知识库检索的具体医学问题，因此我不能根据它给出判断或建议。\n\n"
                    + "请补充文字问题（例如“这份化验单说明什么”“这个舌象在高血压资料里怎么讲”），或上传更清晰、包含检查项目/数值/药名的图片。";
        }
        String findings = value(analysis.get("visualFindings"));
        String visible = value(analysis.get("visibleText"));
        String desc = findings.isBlank() ? visible : findings;
        desc = desc.replaceAll("[。；;，,]+$", "");
        String descPart = desc.isBlank() ? "" : "：" + desc;
        return safety + "这张图片的内容是" + descPart + "。\n\n"
                + "这是一张普通图片，我只做客观描述，没有检索医学知识库，也不做医学判断。";
    }

    /**
     * 医学图片检索不到资料：固定安全话术，绝不拿模型常识补答。
     */
    private String noKnowledgeReply(Map<String, Object> analysis, String searchQuery) {
        String type = value(analysis.get("imageType"));
        String safety = safetyPrefix(analysis);
        String shortQuery = searchQuery.length() > 60 ? searchQuery.substring(0, 60) + "…" : searchQuery;
        String tips = "可尝试：① 换一种更具体的问法；② 确认已勾选高血压、糖尿病或冠心病知识库；③ 补充图片中的关键数值/药名。";
        return safety + "我识别到图片中的医学信息（" + type + "），并按“" + shortQuery + "”检索了当前选中的知识库，"
                + "但没有找到足够相关的资料，因此不能根据这张图片给出判断、剂量或治疗建议。\n\n" + tips;
    }

    private String safetyPrefix(Map<String, Object> analysis) {
        String safety = value(analysis.get("safetyFlag"));
        if ("urgent".equals(safety)) {
            return "⚠️ 图片中如可见持续胸痛、意识不清、严重出血、呼吸困难等急症表现，请立即拨打120或前往急诊。\n\n";
        }
        if ("medication_risk".equals(safety)) {
            return "⚠️ 图片涉及药物/处方，请勿自行调整剂量、停药或换药，需由医生或药师确认。\n\n";
        }
        return "";
    }

    private ImagePayload decodeImage(String dataUrl) throws IOException {
        if (dataUrl == null || dataUrl.isBlank()) {
            throw new IllegalArgumentException("请先选择一张图片");
        }
        if (!dataUrl.startsWith("data:image/")) {
            throw new IllegalArgumentException("不支持的图片格式");
        }
        int comma = dataUrl.indexOf(',');
        if (comma < 0) {
            throw new IllegalArgumentException("图片数据不完整");
        }
        String meta = dataUrl.substring(5, comma);
        if (!meta.toLowerCase().contains("base64")) {
            throw new IllegalArgumentException("图片必须使用 base64 编码");
        }
        String mime = meta.split(";")[0].toLowerCase();
        if (!mime.equals("image/jpeg") && !mime.equals("image/jpg")
                && !mime.equals("image/png") && !mime.equals("image/webp")) {
            throw new IllegalArgumentException("只支持 JPG、PNG、WEBP 图片");
        }

        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(dataUrl.substring(comma + 1).replaceAll("\\s", ""));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("图片 base64 数据无效");
        }
        if (bytes.length == 0) {
            throw new IllegalArgumentException("图片内容为空");
        }
        if (bytes.length > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("图片过大，请压缩到 8MB 以内");
        }

        // 校验确实是图片，避免把任意二进制内容送进视觉模型。
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(bytes));
        if (decoded == null) {
            throw new IllegalArgumentException("图片文件无法解析，请换一张 JPG/PNG 图片");
        }
        return new ImagePayload(bytes, mime);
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
        if (msg == null || msg.isBlank()) {
            msg = e.getClass().getSimpleName();
        }
        return msg.length() > 500 ? msg.substring(0, 500) : msg;
    }

    private record ImagePayload(byte[] bytes, String mime) {
    }
}
