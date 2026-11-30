package com.hlk.admin.web;

import com.hlk.admin.client.AnythingLlmClient;
import com.hlk.admin.repo.KbRepository;
import com.hlk.admin.service.InitSyncService;
import com.hlk.admin.service.KbService;
import com.hlk.admin.service.SourceImportService;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import jakarta.servlet.http.HttpServletResponse;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 知识库管理接口
 *  GET  /api/kb/sources                知识源列表
 *  GET  /api/kb/documents              文档分页（名称/状态/索引/知识源）
 *  POST /api/kb/documents/{id}/sync    单个同步
 *  POST /api/kb/documents/batch-sync   批量同步
 *  DELETE /api/kb/documents/{id}       删除
 *  POST /api/kb/documents/batch-delete 批量删除
 *  GET  /api/kb/device-models          设备型号
 *  GET  /api/kb/tags                   知识标识
 *  GET  /api/kb/stats/overview         概览统计
 */
@RestController
@RequestMapping("/api/kb")
public class KbController {

    private final KbRepository repo;
    private final KbService service;
    private final InitSyncService initSyncService;
    private final SourceImportService sourceImportService;
    private final AnythingLlmClient llmClient;

    public KbController(KbRepository repo, KbService service,
                        InitSyncService initSyncService,
                        SourceImportService sourceImportService,
                        AnythingLlmClient llmClient) {
        this.repo = repo;
        this.service = service;
        this.initSyncService = initSyncService;
        this.sourceImportService = sourceImportService;
        this.llmClient = llmClient;
    }

    @GetMapping("/sources")
    public List<Map<String, Object>> sources() {
        return repo.listSources();
    }

    /** 知识源管理页：台账数据 + 向量库实际文档数 */
    @GetMapping("/sources/detail")
    public List<Map<String, Object>> sourcesDetail() {
        List<Map<String, Object>> list = repo.listSourcesFull();
        for (Map<String, Object> s : list) {
            Object slugObj = s.get("slug");
            if (slugObj == null) {
                s.put("remoteCount", -1);
                continue;
            }
            try {
                s.put("remoteCount", llmClient.workspaceDocuments(String.valueOf(slugObj)).size());
            } catch (Exception e) {
                s.put("remoteCount", -1);
            }
        }
        return list;
    }

    /** 新建知识源：同步在 AnythingLLM 里建工作区 */
    @PostMapping("/sources")
    public Map<String, Object> createSource(@RequestBody Map<String, Object> body) {
        String name = body.get("name") == null ? "" : String.valueOf(body.get("name")).trim();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("知识源名称不能为空");
        }
        Map<String, Object> ws = llmClient.createWorkspace(name);
        String slug = String.valueOf(ws.get("slug"));
        repo.insertSource(name, slug, repo.nextSort());
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("slug", slug);
        return res;
    }

    /** 编辑知识源：名称 / 状态 / 排序（本地台账） */
    @PutMapping("/sources/{id}")
    public Map<String, Object> updateSource(@PathVariable int id, @RequestBody Map<String, Object> body) {
        String name = body.get("name") == null ? null : String.valueOf(body.get("name"));
        String status = body.get("status") == null ? null : String.valueOf(body.get("status"));
        Integer sort = body.get("sort") == null ? null : Integer.valueOf(String.valueOf(body.get("sort")));
        repo.updateSource(id, name, status, sort);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        return res;
    }

    /** 删除知识源：删 AnythingLLM 工作区 + 台账文档 + 知识源记录 */
    @DeleteMapping("/sources/{id}")
    public Map<String, Object> deleteSource(@PathVariable int id) {
        Map<String, Object> src = repo.findSource(id);
        if (src == null) {
            throw new IllegalArgumentException("知识源不存在");
        }
        Object slug = src.get("slug");
        String err = null;
        if (slug != null) {
            try {
                llmClient.deleteWorkspace(String.valueOf(slug));
            } catch (Exception e) {
                err = e.getMessage();
            }
        }
        repo.deleteSourceCascade(id);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        if (err != null) {
            res.put("warning", "向量库工作区删除失败：" + err);
        }
        return res;
    }

    @GetMapping("/documents")
    public Map<String, Object> documents(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String docStatus,
            @RequestParam(required = false) String indexStatus,
            @RequestParam(required = false) Integer sourceId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.pageDocuments(name, docStatus, indexStatus, sourceId, page, size);
    }

    /** 导出当前筛选结果为 xlsx */
    @GetMapping("/stats/source-distribution")
    public List<Map<String, Object>> sourceDistribution() {
        return repo.sourceDistribution();
    }

    @GetMapping("/stats/status-distribution")
    public List<Map<String, Object>> statusDistribution() {
        return repo.statusDistribution();
    }

    @GetMapping("/stats/trend")
    public List<Map<String, Object>> syncTrend(@RequestParam(defaultValue = "7") int days) {
        return repo.syncTrend(days);
    }

    @GetMapping("/stats/recent-documents")
    public List<Map<String, Object>> recentDocs(@RequestParam(defaultValue = "8") int limit) {
        return repo.recentDocs(limit);
    }

    @GetMapping("/documents/export")
    public void export(HttpServletResponse response,
                       @RequestParam(required = false) String name,
                       @RequestParam(required = false) String docStatus,
                       @RequestParam(required = false) String indexStatus,
                       @RequestParam(required = false) Integer sourceId) throws IOException {
        try (XSSFWorkbook wb = buildDocWorkbook(name, docStatus, indexStatus, sourceId)) {
            String fileName = "知识库文档列表.xlsx";
            String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8).replace("+", "%20");
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader("Content-Disposition",
                    "attachment; filename=\"" + encoded + "\"; filename*=UTF-8''" + encoded);
            wb.write(response.getOutputStream());
        }
    }

    /**
     * 导出并直接写入本机磁盘（绕过浏览器下载通道，Edge 该 profile 下载不落盘）
     * 返回 { path, rows, fileName }
     */
    @GetMapping("/documents/export-local")
    public Map<String, Object> exportLocal(@RequestParam(required = false) String name,
                                           @RequestParam(required = false) String docStatus,
                                           @RequestParam(required = false) String indexStatus,
                                           @RequestParam(required = false) Integer sourceId,
                                           @RequestParam(required = false) String fileBase) throws IOException {
        List<Map<String, Object>> rows = repo.pageDocuments(name, docStatus, indexStatus, sourceId, 0, 10000);
        String base = fileBase == null || fileBase.isBlank() ? "知识库文档列表" : fileBase;
        String fileName = base + "_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + ".xlsx";

        Path dir = Paths.get(exportDir());
        Files.createDirectories(dir);
        Path target = dir.resolve(fileName);

        try (XSSFWorkbook wb = buildDocWorkbook(name, docStatus, indexStatus, sourceId);
             FileOutputStream out = new FileOutputStream(target.toFile())) {
            wb.write(out);
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("path", target.toAbsolutePath().toString());
        res.put("fileName", fileName);
        res.put("rows", Math.max(rows.size(), 0));
        return res;
    }

    /** 在资源管理器中定位到导出文件 */
    @PostMapping("/documents/reveal")
    public Map<String, Object> reveal(@RequestBody Map<String, String> body) {
        Map<String, Object> res = new LinkedHashMap<>();
        String path = body == null ? null : body.get("path");
        if (path == null || path.isBlank() || !Files.exists(Paths.get(path))) {
            res.put("success", false);
            res.put("message", "文件不存在");
            return res;
        }
        try {
            new ProcessBuilder("explorer.exe", "/select,", path).start();
            res.put("success", true);
        } catch (IOException e) {
            res.put("success", false);
            res.put("message", e.getMessage());
        }
        return res;
    }

    private String exportDir() {
        String dir = System.getProperty("hlk.export.dir");
        if (dir == null || dir.isBlank()) {
            dir = System.getenv("HLK_EXPORT_DIR");
        }
        if (dir == null || dir.isBlank()) {
            dir = Paths.get(System.getProperty("user.dir")).resolve("..").resolve("exports")
                    .toAbsolutePath().normalize().toString();
        }
        return dir;
    }

    private XSSFWorkbook buildDocWorkbook(String name, String docStatus, String indexStatus, Integer sourceId) {
        List<Map<String, Object>> rows = repo.pageDocuments(name, docStatus, indexStatus, sourceId, 0, 10000);
        XSSFWorkbook wb = new XSSFWorkbook();
        Sheet sheet = wb.createSheet("文档列表");
        String[] heads = {"文档名称", "所属知识源", "类型", "大小(KB)", "文档状态", "索引状态", "最近同步时间"};

        CellStyle headStyle = wb.createCellStyle();
        Font font = wb.createFont();
        font.setBold(true);
        headStyle.setFont(font);

        Row headRow = sheet.createRow(0);
        for (int i = 0; i < heads.length; i++) {
            Cell cell = headRow.createCell(i);
            cell.setCellValue(heads[i]);
            cell.setCellStyle(headStyle);
        }

        int r = 1;
        for (Map<String, Object> row : rows) {
            Row data = sheet.createRow(r++);
            data.createCell(0).setCellValue(text(row.get("title")));
            data.createCell(1).setCellValue(text(row.get("sourceName")));
            data.createCell(2).setCellValue(text(row.get("fileType")));
            Object size = row.get("sizeKb");
            if (size instanceof Number) {
                data.createCell(3).setCellValue(((Number) size).doubleValue());
            } else {
                data.createCell(3).setCellValue("");
            }
            data.createCell(4).setCellValue(text(row.get("docStatus")));
            data.createCell(5).setCellValue(text(row.get("indexStatus")));
            data.createCell(6).setCellValue(text(row.get("lastSyncAt")));
        }
        sheet.setColumnWidth(0, 46 * 256);
        for (int i = 1; i < heads.length; i++) {
            sheet.setColumnWidth(i, 16 * 256);
        }
        return wb;
    }

    private String text(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    @PostMapping("/documents/init-sync")
    public Map<String, Object> initSync() {
        return initSyncService.start();
    }

    @GetMapping("/documents/init-sync/status")
    public Map<String, Object> initSyncStatus() {
        return initSyncService.status();
    }

    /** 一键部署：把「知识库源文档」逐篇导入 AnythingLLM 并建向量 */
    @PostMapping("/documents/import-source-docs")
    public Map<String, Object> importSourceDocs() {
        return sourceImportService.start();
    }

    @GetMapping("/documents/import-status")
    public Map<String, Object> importSourceStatus() {
        return sourceImportService.status();
    }

    @PostMapping("/documents/upload")
    public Map<String, Object> upload(@RequestParam("file") MultipartFile file,
                                      @RequestParam("sourceId") Integer sourceId) throws IOException {
        return service.upload(file, sourceId);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> onError(Exception e) {
        Map<String, Object> m = new LinkedHashMap<>();
        boolean dbError = e instanceof org.springframework.dao.DataAccessException
                || e instanceof java.sql.SQLException;
        if (dbError) {
            m.put("code", 500);
            m.put("message", "数据库连接失败：请先启动本机 MySQL 服务（服务名 mysql80，端口 3306），然后刷新页面重试");
        } else {
            m.put("message", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
        return ResponseEntity.status(500).body(m);
    }

    @PostMapping("/documents/{id}/sync")
    public Map<String, Object> sync(@PathVariable Long id) {
        return service.sync(id);
    }

    @PostMapping("/documents/batch-sync")
    public Map<String, Object> batchSync(@RequestBody Map<String, List<Long>> body) {
        return service.batchSync(body.get("ids"));
    }

    @DeleteMapping("/documents/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        return service.delete(id);
    }

    /** 编辑文档：改台账别名 / 类型（AnythingLLM 侧无改标题接口） */
    @PutMapping("/documents/{id}")
    public Map<String, Object> updateDocument(@PathVariable Long id, @RequestBody Map<String, String> body) {
        String title = body == null ? null : body.get("title");
        String fileType = body == null ? null : body.get("fileType");
        Map<String, Object> res = new LinkedHashMap<>();
        if (title == null || title.isBlank()) {
            res.put("success", false);
            res.put("message", "文档名称不能为空");
            return res;
        }
        repo.updateDocumentMeta(id, title.trim(), fileType == null || fileType.isBlank() ? "txt" : fileType.trim());
        res.put("success", true);
        res.put("message", "已更新台账名称（AnythingLLM 中的原始标题不变）");
        return res;
    }

    @PostMapping("/documents/batch-delete")
    public Map<String, Object> batchDelete(@RequestBody Map<String, List<Long>> body) {
        return service.batchDelete(body.get("ids"));
    }

    @GetMapping("/device-models")
    public List<Map<String, Object>> deviceModels() {
        return repo.listDeviceModels();
    }

    /** 设备型号管理页列表（带创建时间） */
    @GetMapping("/device-models/detail")
    public List<Map<String, Object>> deviceModelsDetail() {
        return repo.listDeviceModelsFull();
    }

    @PostMapping("/device-models")
    public Map<String, Object> createDeviceModel(@RequestBody Map<String, Object> body) {
        String code = body.get("code") == null ? "" : String.valueOf(body.get("code")).trim();
        String name = body.get("name") == null ? "" : String.valueOf(body.get("name")).trim();
        if (code.isEmpty() || name.isEmpty()) {
            throw new IllegalArgumentException("设备编码与型号名称都不能为空");
        }
        if (repo.countDeviceByCode(code) > 0) {
            throw new IllegalArgumentException("设备编码「" + code + "」已存在");
        }
        String remark = body.get("remark") == null ? "" : String.valueOf(body.get("remark"));
        repo.insertDeviceModel(code, name, remark);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        return res;
    }

    @PutMapping("/device-models/{id}")
    public Map<String, Object> updateDeviceModel(@PathVariable int id, @RequestBody Map<String, Object> body) {
        String code = body.get("code") == null ? "" : String.valueOf(body.get("code")).trim();
        String name = body.get("name") == null ? "" : String.valueOf(body.get("name")).trim();
        if (code.isEmpty() || name.isEmpty()) {
            throw new IllegalArgumentException("设备编码与型号名称都不能为空");
        }
        String remark = body.get("remark") == null ? "" : String.valueOf(body.get("remark"));
        repo.updateDeviceModel(id, code, name, remark);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        return res;
    }

    @DeleteMapping("/device-models/{id}")
    public Map<String, Object> deleteDeviceModel(@PathVariable int id) {
        repo.deleteDeviceModel(id);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        return res;
    }

    @GetMapping("/tags")
    public List<Map<String, Object>> tags() {
        return repo.listTags();
    }

    /** 知识标识管理页列表（带创建时间） */
    @GetMapping("/tags/detail")
    public List<Map<String, Object>> tagsDetail() {
        return repo.listTagsFull();
    }

    @PostMapping("/tags")
    public Map<String, Object> createTag(@RequestBody Map<String, Object> body) {
        String name = body.get("name") == null ? "" : String.valueOf(body.get("name")).trim();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("标识名称不能为空");
        }
        if (repo.countTagByName(name) > 0) {
            throw new IllegalArgumentException("标识「" + name + "」已存在");
        }
        String color = body.get("color") == null ? "blue" : String.valueOf(body.get("color"));
        repo.insertTag(name, color);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        return res;
    }

    @PutMapping("/tags/{id}")
    public Map<String, Object> updateTag(@PathVariable int id, @RequestBody Map<String, Object> body) {
        String name = body.get("name") == null ? "" : String.valueOf(body.get("name")).trim();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("标识名称不能为空");
        }
        String color = body.get("color") == null ? "blue" : String.valueOf(body.get("color"));
        repo.updateTag(id, name, color);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        return res;
    }

    @DeleteMapping("/tags/{id}")
    public Map<String, Object> deleteTag(@PathVariable int id) {
        repo.deleteTag(id);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        return res;
    }

    @GetMapping("/stats/overview")
    public Map<String, Object> overview() {
        Map<String, Object> data = new LinkedHashMap<>(repo.statsOverview());
        return data;
    }
}
