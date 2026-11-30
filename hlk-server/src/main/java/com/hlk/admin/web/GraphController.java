package com.hlk.admin.web;

import com.hlk.admin.service.GraphService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 知识图谱接口
 *  GET  /api/kb/graph/overview          图谱全量数据（节点/关系/统计）
 *  GET  /api/kb/graph/node/{id}         节点详情（描述 + 关联节点列表）
 *  GET  /api/kb/graph/search            按名称搜索节点
 *  POST /api/kb/graph/rebuild           从知识库源文档重建图谱
 */
@RestController
@RequestMapping("/api/kb/graph")
public class GraphController {

    private final GraphService service;

    public GraphController(GraphService service) {
        this.service = service;
    }

    @GetMapping("/overview")
    public Map<String, Object> overview(@RequestParam(required = false) String q,
                                        @RequestParam(required = false) String doc) {
        return service.overview(q, doc);
    }

    @GetMapping("/node/{id}")
    public Map<String, Object> nodeDetail(@PathVariable long id) {
        return service.nodeDetail(id);
    }

    @GetMapping("/search")
    public Object search(@RequestParam(required = false) String q) {
        return service.search(q);
    }

    @PostMapping("/rebuild")
    public Map<String, Object> rebuild() {
        return service.rebuild();
    }
}
