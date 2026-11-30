package com.hlk.admin.service;

import com.hlk.admin.repo.GraphRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 知识图谱构建：从「知识库源文档」抽取 疾病 / 证型 / 症状 / 方剂 / 中药 / 食物 / 穴位 / 治法
 * 节点与关系，落库到 kb_graph_node / kb_graph_edge。重建会整表刷新。
 *
 * 抽取策略以规则为主：文档头部「关键词」行 + 正文的“常见表现/代表方/组成/饮食宜/穴位/治法”行。
 * 规则抽不到的空档由内置的慢病种子图谱兜底，保证图谱始终可看、可点。
 */
@Service
public class GraphService {

    private static final int MAX_NODES = 600;
    private static final int MAX_FILE_BYTES = 2 * 1024 * 1024;

    private static final Pattern FORMULA_PATTERN =
            Pattern.compile("[\\u4e00-\\u9fa5]{2,12}(汤|丸|散|饮|丹|剂|片|颗粒|胶囊)");

    private static final Set<String> STOP = Set.of(
            "宜", "忌", "少", "多", "可", "不宜", "适量", "每日", "进食", "食用", "摄入", "限制",
            "避免", "禁", "不", "与", "和", "及", "等", "或", "应", "需", "注意", "建议", "患者",
            "人群", "知识", "条目", "慢病", "中医", "健康", "资料", "指南", "参考", "依据", "说明");

    private static final Set<String> DISEASES = Set.of("高血压", "糖尿病", "冠心病", "胸痹", "消渴", "眩晕病", "高血脂", "血脂异常");

    private static final Set<String> ZX = Set.of(
            "肝阳上亢", "阴虚阳亢", "痰湿中阻", "气血亏虚", "阴阳两虚", "冲任失调", "肝火亢盛",
            "瘀血阻络", "气阴两虚", "阴虚燥热", "肾阴亏虚", "脾胃气虚", "心血瘀阻", "痰瘀互结",
            "心肾阳虚", "心气不足", "寒凝心脉", "心阳不振", "气滞血瘀", "肝郁气滞", "脾虚湿盛",
            "湿热内蕴", "水饮凌心", "肝风内动", "血虚生风", "肾阳虚衰", "脾胃虚弱", "肝肾阴虚",
            "阴虚内热", "气虚血瘀", "痰浊闭阻", "痰火扰心", "心脾两虚", "心阴虚", "心血虚");

    private static final Set<String> SYMPTOM = Set.of(
            "头晕", "头痛", "头胀", "头胀头痛", "头重如裹", "头重", "眩晕", "视物模糊", "视物旋转",
            "面红目赤", "目赤", "目眩", "耳鸣", "口苦", "口干", "口干咽燥", "口黏", "口淡", "口臭",
            "急躁易怒", "烦躁", "易怒", "失眠", "失眠多梦", "多梦", "心悸", "心慌", "胸闷", "胸痛",
            "刺痛", "隐痛", "绞痛", "气短", "乏力", "倦怠乏力", "神疲", "腰膝酸软", "腰酸", "膝软",
            "五心烦热", "潮热", "盗汗", "自汗", "畏寒", "肢冷", "四肢不温", "肢体麻木", "麻木",
            "手抖", "抽搐", "恶心", "呕吐", "痰多", "咳嗽", "气喘", "呼吸困难", "水肿", "浮肿",
            "便溏", "大便黏滞", "便秘", "腹泻", "纳差", "食欲不振", "消谷善饥", "多饮", "多尿",
            "尿频", "夜尿多", "消瘦", "体重下降", "肥胖", "形体偏胖", "脱发", "白发", "健忘",
            "注意力不集中", "烘热", "面色萎黄", "面色苍白", "唇暗", "舌红", "舌淡", "舌暗",
            "苔黄", "苔白", "苔腻", "苔少", "苔薄", "脉弦", "脉细", "脉数", "脉滑", "脉涩",
            "脉沉", "脉浮", "脉弱", "齿痕", "裂纹舌", "瘀斑", "皮肤干燥", "皮肤瘙痒", "疮疡",
            "伤口不愈", "溃烂", "坏疽", "晕厥", "黑蒙", "偏瘫", "言语不清");

    private static final Set<String> HERB = Set.of(
            "人参", "党参", "太子参", "西洋参", "黄芪", "白术", "炒白术", "生白术", "茯苓", "炙甘草",
            "甘草", "生姜", "大枣", "半夏", "法半夏", "姜半夏", "制半夏", "天麻", "橘红", "陈皮",
            "川芎", "当归", "酒当归", "白芍", "赤芍", "熟地黄", "生地黄", "山药", "山茱萸", "酒萸肉",
            "牡丹皮", "泽泻", "桂枝", "柴胡", "升麻", "葛根", "丹参", "红花", "桃仁", "郁金", "薤白",
            "瓜蒌", "枳壳", "枳实", "桔梗", "牛膝", "杜仲", "钩藤", "石决明", "决明子", "菊花",
            "枸杞子", "桑寄生", "益母草", "车前子", "玉米须", "罗布麻", "三七", "水蛭", "地龙",
            "全蝎", "蜈蚣", "酸枣仁", "五味子", "麦冬", "天冬", "玄参", "女贞子", "墨旱莲", "菟丝子",
            "淫羊藿", "肉桂", "附子", "制附子", "干姜", "细辛", "麻黄", "石膏", "知母", "黄柏",
            "栀子", "龙胆草", "黄芩", "黄连", "金银花", "连翘", "蒲公英", "板蓝根", "薄荷", "桑叶",
            "芦根", "天花粉", "葛花", "玉竹", "沙参", "百合", "石斛", "阿胶", "鹿茸", "龟板", "鳖甲",
            "龙骨", "牡蛎", "磁石", "珍珠母", "夜交藤", "合欢皮", "远志", "石菖蒲", "香附", "木香",
            "砂仁", "厚朴", "苍术", "薏苡仁", "白扁豆", "莲子", "芡实", "山楂", "神曲", "麦芽",
            "莱菔子", "鸡内金", "荷叶", "桑白皮", "葶苈子", "杏仁", "川贝母", "浙贝母", "枇杷叶",
            "竹茹", "旋覆花", "代赭石", "延胡索", "姜黄", "补骨脂", "肉苁蓉", "锁阳", "灵芝",
            "何首乌", "制何首乌", "白及", "白蔹", "白薇", "玄明粉", "大黄", "芒硝", "番泻叶",
            "乌梅", "山茱萸肉", "熟地", "生地", "丹皮", "淮山药", "苡仁", "米仁", "苏叶", "苏梗",
            "藿香", "佩兰", "苍耳子", "辛夷", "白芷", "蔓荆子", "桑枝", "秦艽", "防己", "威灵仙",
            "豨莶草", "独活", "羌活", "青风藤", "海风藤", "络石藤", "丝瓜络", "五加皮", "狗脊",
            "续断", "骨碎补", "桑椹", "桑螵蛸", "金樱子", "覆盆子", "沙苑子", "韭菜子", "蛇床子",
            "海螵蛸", "瓦楞子", "白果", "银杏叶", "柿蒂", "刀豆", "沉香", "丁香", "小茴香",
            "高良姜", "花椒", "胡椒", "荜茇", "荜澄茄", "吴茱萸", "艾叶", "炮姜", "灶心土");

    private static final Set<String> FOOD = Set.of(
            "芹菜", "茼蒿", "荸荠", "燕麦", "玉米", "荞麦", "黑米", "糙米", "苦瓜", "洋葱", "大蒜",
            "黑木耳", "银耳", "海带", "紫菜", "冬瓜", "黄瓜", "西红柿", "番茄", "菠菜", "油菜",
            "西兰花", "胡萝卜", "南瓜", "红薯", "绿豆", "赤小豆", "黑豆", "豆腐", "豆浆", "核桃",
            "花生", "黑芝麻", "芝麻", "亚麻籽", "深海鱼", "三文鱼", "沙丁鱼", "瘦肉", "鸡胸肉",
            "鸡蛋", "牛奶", "酸奶", "猕猴桃", "苹果", "香蕉", "蓝莓", "草莓", "葡萄", "柚子",
            "橙子", "柠檬", "桑葚", "石榴", "梨", "西瓜", "桃子", "荔枝", "桂圆", "大枣粥",
            "薏米", "小米", "山药粥", "莲子粥", "百合粥", "枸杞粥", "菊花茶", "决明子茶",
            "山楂茶", "玉米须茶", "芹菜汁", "苦瓜汁", "洋葱汁", "醋泡花生", "凉拌海带",
            "黑木耳炒", "香菇", "蘑菇", "竹笋", "莴笋", "空心菜", "生菜", "白菜", "卷心菜",
            "韭菜", "蒜苔", "西葫芦", "茄子", "青椒", "魔芋", "燕麦片", "全麦", "糙米饭");

    private static final Set<String> POINT = Set.of(
            "太冲", "风池", "曲池", "足三里", "三阴交", "内关", "神门", "合谷", "百会", "涌泉",
            "丰隆", "中脘", "气海", "关元", "太溪", "阳陵泉", "阴陵泉", "血海", "膈俞", "肝俞",
            "肾俞", "脾俞", "心俞", "膻中", "天枢", "列缺", "照海", "复溜", "悬钟", "曲泽",
            "劳宫", "大椎", "命门", "耳穴", "耳尖", "降压沟", "安眠", "印堂", "太阳穴", "四神聪");

    private static final Set<String> METHOD = Set.of(
            "平肝潜阳", "滋阴降火", "补益肝肾", "健脾化痰", "活血化瘀", "化痰通络", "益气养阴",
            "温阳益气", "疏肝解郁", "宁心安神", "养心安神", "清热泻火", "祛风化痰", "通阳散结",
            "理气宽胸", "益气活血", "温补肾阳", "滋补肾阴", "清热润肺", "生津止渴", "健脾益气",
            "补气养血", "平肝熄风", "化痰祛湿", "逐瘀通络", "益气温阳", "育阴潜阳", "调和气血",
            "补中益气", "升阳举陷", "温经通脉", "解肌发表", "清热利湿", "利水渗湿", "健脾祛湿",
            "温中散寒", "补血调血", "养血调经", "缓急止痛", "收敛固涩", "固表止汗", "托毒排脓",
            "生津养血", "敛疮生肌", "安胎", "调和诸药", "祛痰止咳", "清热解毒", "润肠通便",
            "滋阴补肾", "补肾填精", "阴阳双补", "活血行气", "散寒止痛", "回阳救逆", "和解少阳",
            "辛温解表", "辛凉解表", "益气固表", "化痰止咳", "软坚散结", "宁心", "安神定志",
            "活血调经", "凉血止血", "温经止血", "收敛止血", "化瘀止血", "补血活血", "行气止痛",
            "消食导滞", "化湿醒脾", "利水消肿", "清热", "化痰", "祛湿", "健脾", "补肾", "养肝",
            "清肝", "平肝", "熄风", "养血", "补气", "温阳", "滋阴", "通络", "调经", "止痛");

    private final GraphRepository repo;

    @Value("${hlk.document-root}")
    private String root;

    public GraphService(GraphRepository repo) {
        this.repo = repo;
    }

    /* ==================== 查询 ==================== */

    public Map<String, Object> overview(String q, String doc) {
        List<Map<String, Object>> nodes = repo.listNodes();
        List<Map<String, Object>> edges = repo.listEdges();

        Set<Long> keepNodes = new HashSet<>();
        String query = q == null ? "" : q.trim();
        String docFilter = doc == null ? "" : doc.trim();

        if (!query.isEmpty()) {
            for (Map<String, Object> node : nodes) {
                String name = String.valueOf(node.getOrDefault("name", ""));
                if (name.contains(query)) {
                    keepNodes.add(((Number) node.get("id")).longValue());
                }
            }
        } else if (!docFilter.isEmpty()) {
            for (Map<String, Object> edge : edges) {
                if (docFilter.equals(String.valueOf(edge.getOrDefault("docTitle", "")))) {
                    keepNodes.add(((Number) edge.get("sourceId")).longValue());
                    keepNodes.add(((Number) edge.get("targetId")).longValue());
                }
            }
        }

        if (!keepNodes.isEmpty()) {
            List<Map<String, Object>> filteredEdges = new ArrayList<>();
            for (Map<String, Object> edge : edges) {
                long s = ((Number) edge.get("sourceId")).longValue();
                long t = ((Number) edge.get("targetId")).longValue();
                if (keepNodes.contains(s) && keepNodes.contains(t)) {
                    filteredEdges.add(edge);
                }
            }
            List<Map<String, Object>> filteredNodes = new ArrayList<>();
            for (Map<String, Object> node : nodes) {
                if (keepNodes.contains(((Number) node.get("id")).longValue())) {
                    filteredNodes.add(node);
                }
            }
            nodes = filteredNodes;
            edges = filteredEdges;
        }

        // 兜底截断：力导向图超过 600 个节点会卡，按重要度保留。
        if (nodes.size() > MAX_NODES) {
            nodes.sort((a, b) -> Integer.compare(
                    ((Number) b.getOrDefault("weight", 0)).intValue(),
                    ((Number) a.getOrDefault("weight", 0)).intValue()));
            nodes = nodes.subList(0, MAX_NODES);
            keepNodes.clear();
            nodes.forEach(n -> keepNodes.add(((Number) n.get("id")).longValue()));
            edges = edges.stream()
                    .filter(e -> keepNodes.contains(((Number) e.get("sourceId")).longValue())
                            && keepNodes.contains(((Number) e.get("targetId")).longValue()))
                    .toList();
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("nodes", nodes);
        out.put("edges", edges);
        out.put("stats", stats(nodes, edges));
        return out;
    }

    public Map<String, Object> nodeDetail(long id) {
        Map<String, Object> node = repo.findNode(id);
        if (node == null) {
            return null;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("node", node);
        out.put("related", repo.relatedNodes(id));
        return out;
    }

    public List<Map<String, Object>> search(String q) {
        return repo.searchNodes(q);
    }

    private Map<String, Object> stats(List<Map<String, Object>> nodes, List<Map<String, Object>> edges) {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("nodeCount", nodes.size());
        stats.put("edgeCount", edges.size());

        // 按当前返回的节点/关系计算分布（搜索、文档过滤后同样准确）
        Map<String, Integer> catMap = new LinkedHashMap<>();
        for (Map<String, Object> node : nodes) {
            String cat = String.valueOf(node.getOrDefault("category", "未知"));
            catMap.merge(cat, 1, Integer::sum);
        }
        List<Map<String, Object>> cats = new ArrayList<>();
        catMap.entrySet().stream()
                .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                .forEach(e -> cats.add(Map.of("category", e.getKey(), "count", e.getValue())));

        Map<String, Integer> relMap = new LinkedHashMap<>();
        for (Map<String, Object> edge : edges) {
            String rel = String.valueOf(edge.getOrDefault("relation", "相关"));
            relMap.merge(rel, 1, Integer::sum);
        }
        List<Map<String, Object>> rels = new ArrayList<>();
        relMap.entrySet().stream()
                .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                .forEach(e -> rels.add(Map.of("relation", e.getKey(), "count", e.getValue())));

        stats.put("categories", cats);
        stats.put("relations", rels);
        stats.put("builtAt", repo.allMeta().get("built_at"));
        stats.put("docCount", repo.allMeta().get("doc_count"));
        return stats;
    }

    /* ==================== 重建 ==================== */

    public synchronized Map<String, Object> rebuild() {
        repo.clearAll();
        Builder b = new Builder();
        seed(b);

        Path base = Paths.get(root).toAbsolutePath().normalize();
        int docCount = 0;
        if (Files.isDirectory(base)) {
            try (Stream<Path> stream = Files.walk(base, 3)) {
                List<Path> files = stream.filter(Files::isRegularFile).toList();
                for (Path file : files) {
                    String name = file.getFileName().toString().toLowerCase();
                    if (!name.endsWith(".txt") && !name.endsWith(".md")) {
                        continue;
                    }
                    try {
                        if (Files.size(file) > MAX_FILE_BYTES) {
                            continue;
                        }
                        String content = Files.readString(file, StandardCharsets.UTF_8);
                        if (content.isBlank()) {
                            continue;
                        }
                        String folder = file.getParent() == null ? "" : file.getParent().getFileName().toString();
                        parseDoc(file.getFileName().toString(), folder, content, b);
                        docCount++;
                    } catch (IOException ignored) {
                        // 单个文件解析失败不影响整体构建
                    }
                }
            } catch (IOException ignored) {
                // 目录不可读时只保留种子图谱
            }
        }

        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        repo.putMeta("built_at", now);
        repo.putMeta("doc_count", String.valueOf(docCount));
        repo.putMeta("node_count", String.valueOf(repo.countNodes()));
        repo.putMeta("edge_count", String.valueOf(repo.countEdges()));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("builtAt", now);
        result.put("docCount", docCount);
        result.put("nodeCount", repo.countNodes());
        result.put("edgeCount", repo.countEdges());
        result.put("categories", repo.categoryStats());
        result.put("relations", repo.relationStats());
        return result;
    }

    /* ==================== 种子图谱 ==================== */

    private void seed(Builder b) {
        long gxy = b.node("高血压", "疾病", "以体循环动脉压升高为主要表现的心血管综合征，中医多从“眩晕”“头痛”论治。", "内置慢病知识", "通用");
        long tnb = b.node("糖尿病", "疾病", "以慢性高血糖为特征的代谢性疾病，中医属“消渴”范畴。", "内置慢病知识", "通用");
        long gxb = b.node("冠心病", "疾病", "冠状动脉粥样硬化导致心肌缺血缺氧的心脏病，中医属“胸痹”“心痛”范畴。", "内置慢病知识", "通用");
        b.edge(gxy, tnb, "合并风险", "内置慢病知识");
        b.edge(gxy, gxb, "合并风险", "内置慢病知识");
        b.edge(tnb, gxb, "血管风险", "内置慢病知识");

        long ganyang = b.node("肝阳上亢证", "证型", "多因长期紧张、郁怒化火，肝肾阴虚于下、肝阳亢逆于上，常见于中青年高血压。", "内置慢病知识", "高血压");
        b.edge(gxy, ganyang, "辨证分型", "内置慢病知识");
        for (String s : List.of("头胀头痛", "面红目赤", "口苦", "急躁易怒", "失眠多梦", "舌红苔黄", "脉弦有力")) {
            b.edge(ganyang, b.node(s, "症状", "高血压·肝阳上亢证的常见表现之一。", "内置慢病知识", "高血压"), "常见表现", "内置慢病知识");
        }
        b.edge(ganyang, b.node("天麻钩藤饮", "方剂", "平肝熄风、清热活血，用于肝阳上亢、肝风上扰之眩晕头痛。", "内置慢病知识", "高血压"), "常用方剂", "内置慢病知识");
        b.edge(ganyang, b.node("平肝潜阳", "治法", "平息肝阳上亢、潜镇浮越之阳的治疗大法。", "内置慢病知识", "高血压"), "治法", "内置慢病知识");

        long tanshi = b.node("痰湿中阻证", "证型", "脾虚生湿、聚湿成痰，清阳不升，常见于形体偏胖的高血压人群。", "内置慢病知识", "高血压");
        b.edge(gxy, tanshi, "辨证分型", "内置慢病知识");
        for (String s : List.of("头重如裹", "胸闷恶心", "苔白腻", "痰多")) {
            b.edge(tanshi, b.node(s, "症状", "高血压·痰湿中阻证的常见表现之一。", "内置慢病知识", "高血压"), "常见表现", "内置慢病知识");
        }
        b.edge(tanshi, b.node("半夏白术天麻汤", "方剂", "化痰熄风、健脾祛湿，为治风痰眩晕的代表方。", "内置慢病知识", "高血压"), "常用方剂", "内置慢病知识");
        b.edge(tanshi, b.node("健脾化痰", "治法", "健运脾胃以杜生痰之源、化解已生之痰的治法。", "内置慢病知识", "高血压"), "治法", "内置慢病知识");

        long yinxu = b.node("阴虚阳亢证", "证型", "肝肾阴虚、阴不制阳，虚阳上亢，多见于老年高血压。", "内置慢病知识", "高血压");
        b.edge(gxy, yinxu, "辨证分型", "内置慢病知识");
        for (String s : List.of("五心烦热", "腰膝酸软", "耳鸣", "潮热盗汗")) {
            b.edge(yinxu, b.node(s, "症状", "高血压·阴虚阳亢证的常见表现之一。", "内置慢病知识", "高血压"), "常见表现", "内置慢病知识");
        }
        b.edge(yinxu, b.node("杞菊地黄丸", "方剂", "滋肾养肝明目，用于肝肾阴亏之眩晕耳鸣、视物昏花。", "内置慢病知识", "高血压"), "常用方剂", "内置慢病知识");
        b.edge(yinxu, b.node("滋阴降火", "治法", "滋养阴液、清降虚火的治疗大法。", "内置慢病知识", "高血压"), "治法", "内置慢病知识");

        long qiyin = b.node("气阴两虚证", "证型", "气虚与阴虚并见，消渴病中后期多见。", "内置慢病知识", "糖尿病");
        b.edge(tnb, qiyin, "辨证分型", "内置慢病知识");
        for (String s : List.of("乏力", "气短", "口干咽燥", "多饮")) {
            b.edge(qiyin, b.node(s, "症状", "糖尿病·气阴两虚证的常见表现之一。", "内置慢病知识", "糖尿病"), "常见表现", "内置慢病知识");
        }
        b.edge(qiyin, b.node("玉泉丸", "方剂", "益气养阴、生津止渴，用于消渴气阴两伤。", "内置慢病知识", "糖尿病"), "常用方剂", "内置慢病知识");
        b.edge(qiyin, b.node("益气养阴", "治法", "补益元气、滋养阴液的治法。", "内置慢病知识", "糖尿病"), "治法", "内置慢病知识");

        long xinxue = b.node("心血瘀阻证", "证型", "瘀血痹阻心脉，胸痛如刺，是胸痹心痛的核心证型之一。", "内置慢病知识", "冠心病");
        b.edge(gxb, xinxue, "辨证分型", "内置慢病知识");
        for (String s : List.of("胸痛", "刺痛", "痛有定处", "唇暗")) {
            b.edge(xinxue, b.node(s, "症状", "冠心病·心血瘀阻证的常见表现之一。", "内置慢病知识", "冠心病"), "常见表现", "内置慢病知识");
        }
        b.edge(xinxue, b.node("血府逐瘀汤", "方剂", "活血化瘀、行气止痛，用于胸中血瘀证。", "内置慢病知识", "冠心病"), "常用方剂", "内置慢病知识");
        b.edge(xinxue, b.node("活血化瘀", "治法", "通畅血脉、消散瘀滞的治疗大法。", "内置慢病知识", "冠心病"), "治法", "内置慢病知识");

        // 常用穴位 / 食材
        for (String p : List.of("太冲", "足三里", "三阴交", "内关", "丰隆", "涌泉")) {
            b.edge(ganyang, b.node(p, "穴位", "慢病调护常用穴位，需在专业指导下取穴。", "内置慢病知识", "通用"), "辅助穴位", "内置慢病知识");
        }
        for (String f : List.of("芹菜", "苦瓜", "燕麦", "山楂", "黑木耳", "洋葱", "冬瓜", "海带")) {
            b.edge(gxy, b.node(f, "食物", "慢病食疗常用食材。", "内置慢病知识", "通用"), "食疗食材", "内置慢病知识");
        }
    }

    /* ==================== 文档抽取 ==================== */

    private void parseDoc(String fileName, String folder, String content, Builder b) {
        String workspace = folder;
        String disease = diseaseOf(folder, content);
        if (disease.isEmpty()) {
            disease = "高血压";
        }

        String[] lines = content.split("\\r?\\n");
        String title = null;
        String keywordsLine = null;
        String overview = null;
        List<String> paragraphs = new ArrayList<>();
        boolean inOverview = false;

        for (String line : lines) {
            String t = line.trim();
            if (t.isEmpty()) {
                continue;
            }
            if (t.startsWith("# ") && title == null) {
                title = t.substring(2).trim();
                continue;
            }
            if (t.contains("关键词：") || t.contains("关键词:")) {
                keywordsLine = t.substring(t.indexOf('：') >= 0 ? t.indexOf('：') + 1 : t.indexOf(':') + 1);
                continue;
            }
            if (t.startsWith("## 一、概述") || t.startsWith("## 概述")) {
                inOverview = true;
                continue;
            }
            if (inOverview && t.startsWith("##")) {
                inOverview = false;
                continue;
            }
            if (inOverview) {
                paragraphs.add(t);
            }
        }
        if (!paragraphs.isEmpty()) {
            overview = String.join(" ", paragraphs);
            if (overview.length() > 300) {
                overview = overview.substring(0, 300);
            }
        }

        String shortTitle = fileName.replaceAll("\\.(txt|md|docx|pdf)$", "");

        // 标题直接给出的方剂 / 证型
        List<String> docFormulas = new ArrayList<>();
        String titleFormula = null;
        if (title != null) {
            Matcher m = FORMULA_PATTERN.matcher(title);
            if (m.find()) {
                titleFormula = m.group();
            }
            if (title.contains("证") || title.contains("型")) {
                // 从标题里提证型，如“肝阳上亢证的高血压辨识与调护”
                Matcher zm = Pattern.compile("[\\u4e00-\\u9fa5]{2,10}(证|型)").matcher(title);
                while (zm.find()) {
                    String zx = zm.group();
                    if (!STOP.contains(zx) && (zx.endsWith("证") || zx.endsWith("型"))) {
                        addZx(b, zx, disease, overview, shortTitle, workspace);
                    }
                }
            }
        }

        Map<String, List<String>> keywordNodes = new HashMap<>();

        // 关键词行分类
        if (keywordsLine != null) {
            for (String raw : splitTokens(keywordsLine)) {
                String token = cleanToken(raw);
                if (token.isEmpty()) {
                    continue;
                }
                String cat = classify(token);
                if (cat == null) {
                    continue;
                }
                keywordNodes.computeIfAbsent(cat, k -> new ArrayList<>()).add(token);
            }
        }

        long diseaseId = b.node(disease, "疾病", diseaseDesc(disease), shortTitle, workspace);
        // 标题同时是方剂文档
        long formulaId = 0;
        if (titleFormula != null) {
            formulaId = b.node(titleFormula, "方剂", overview, shortTitle, workspace);
            docFormulas.add(titleFormula);
            keywordNodes.computeIfAbsent("方剂", k -> new ArrayList<>()).add(titleFormula);
        }

        long zxId = 0;
        for (String token : keywordNodes.getOrDefault("证型", List.of())) {
            zxId = b.node(token, "证型", overview, shortTitle, workspace);
            b.edge(diseaseId, zxId, "辨证分型", shortTitle);
        }
        // 标题或关键词没有证型时，找第一个证型节点兜底挂症状
        if (zxId == 0) {
            for (String token : keywordNodes.getOrDefault("证型", List.of())) {
                zxId = b.node(token, "证型", overview, shortTitle, workspace);
                break;
            }
        }

        for (String token : keywordNodes.getOrDefault("症状", List.of())) {
            long id = b.node(token, "症状", null, shortTitle, workspace);
            if (zxId > 0) {
                b.edge(zxId, id, "常见表现", shortTitle);
            } else {
                b.edge(diseaseId, id, "常见表现", shortTitle);
            }
        }
        for (String token : keywordNodes.getOrDefault("方剂", List.of())) {
            long id = b.node(token, "方剂", null, shortTitle, workspace);
            if (formulaId > 0 && !token.equals(titleFormula)) {
                b.edge(formulaId, id, "配伍增效", shortTitle);
            } else if (zxId > 0) {
                b.edge(zxId, id, "常用方剂", shortTitle);
            } else {
                b.edge(diseaseId, id, "常用方剂", shortTitle);
            }
        }
        for (String token : keywordNodes.getOrDefault("中药", List.of())) {
            long id = b.node(token, "中药", null, shortTitle, workspace);
            if (formulaId > 0) {
                b.edge(formulaId, id, "组成", shortTitle);
            } else if (zxId > 0) {
                b.edge(zxId, id, "相关药物", shortTitle);
            } else {
                b.edge(diseaseId, id, "相关药物", shortTitle);
            }
        }
        for (String token : keywordNodes.getOrDefault("食物", List.of())) {
            long id = b.node(token, "食物", null, shortTitle, workspace);
            b.edge(zxId > 0 ? zxId : diseaseId, id, "食疗食材", shortTitle);
        }
        for (String token : keywordNodes.getOrDefault("穴位", List.of())) {
            long id = b.node(token, "穴位", null, shortTitle, workspace);
            b.edge(zxId > 0 ? zxId : diseaseId, id, "辅助穴位", shortTitle);
        }
        for (String token : keywordNodes.getOrDefault("治法", List.of())) {
            long id = b.node(token, "治法", null, shortTitle, workspace);
            b.edge(zxId > 0 ? zxId : diseaseId, id, "治法", shortTitle);
        }

        // 正文抽取：常见表现 / 代表方 / 组成 / 饮食 / 穴位 / 治法
        for (String line : lines) {
            String t = line.trim();
            if (t.contains("常见表现") || t.contains("表现：") || t.contains("症状：")) {
                String seg = t.substring(Math.min(t.length(), indexOfColon(t) + 1));
                for (String raw : splitTokens(seg)) {
                    String token = cleanToken(raw);
                    if (token.isEmpty()) {
                        continue;
                    }
                    String cat = classify(token);
                    if (!"症状".equals(cat)) {
                        continue;
                    }
                    long id = b.node(token, "症状", null, shortTitle, workspace);
                    b.edge(zxId > 0 ? zxId : diseaseId, id, "常见表现", shortTitle);
                }
            } else if (t.contains("代表方") || t.contains("方选") || t.contains("方用") || t.contains("选方")) {
                Matcher m = FORMULA_PATTERN.matcher(t);
                while (m.find()) {
                    long id = b.node(m.group(), "方剂", null, shortTitle, workspace);
                    b.edge(zxId > 0 ? zxId : diseaseId, id, "常用方剂", shortTitle);
                    docFormulas.add(m.group());
                }
            } else if (t.contains("组成") && (t.contains("有") || t.contains("："))) {
                String seg = t.substring(Math.min(t.length(), indexOfColon(t) + 1));
                for (String raw : splitTokens(seg)) {
                    String token = cleanToken(raw);
                    if (token.isEmpty()) {
                        continue;
                    }
                    String cat = classify(token);
                    if (!"中药".equals(cat) && !"食物".equals(cat)) {
                        continue;
                    }
                    long id = b.node(token, cat, null, shortTitle, workspace);
                    if (!docFormulas.isEmpty()) {
                        b.edge(b.node(docFormulas.get(0), "方剂", null, shortTitle, workspace), id, "组成", shortTitle);
                    } else {
                        b.edge(zxId > 0 ? zxId : diseaseId, id, "相关药物", shortTitle);
                    }
                }
            } else if ((t.contains("饮食宜") || t.contains("宜食") || t.contains("可食") || t.contains("多吃"))
                    && !t.contains("不宜")) {
                String seg = t.substring(Math.min(t.length(), indexOfColon(t) + 1));
                for (String raw : splitTokens(seg)) {
                    String token = cleanToken(raw);
                    if (token.isEmpty() || STOP.contains(token)) {
                        continue;
                    }
                    if (HERB.contains(token) || METHOD.contains(token)) {
                        continue;
                    }
                    long id = b.node(token, "食物", null, shortTitle, workspace);
                    b.edge(zxId > 0 ? zxId : diseaseId, id, "食疗食材", shortTitle);
                }
            } else if (t.contains("按揉") || t.contains("按压") || t.contains("按摩") || t.contains("穴位")) {
                for (String p : POINT) {
                    if (t.contains(p)) {
                        long id = b.node(p, "穴位", null, shortTitle, workspace);
                        b.edge(zxId > 0 ? zxId : diseaseId, id, "辅助穴位", shortTitle);
                    }
                }
            } else if (t.contains("调护原则") || t.contains("治则") || t.contains("治法")) {
                for (String m : METHOD) {
                    if (t.contains(m) && m.length() >= 3) {
                        long id = b.node(m, "治法", null, shortTitle, workspace);
                        b.edge(zxId > 0 ? zxId : diseaseId, id, "治法", shortTitle);
                    }
                }
            }
        }
    }

    private int indexOfColon(String line) {
        int idx = line.indexOf('：');
        if (idx >= 0) {
            return idx;
        }
        idx = line.indexOf(':');
        return idx;
    }

    private String cleanToken(String raw) {
        String token = raw.trim().replaceAll("^[《【\\[(]+|[》】\\])]+$", "").trim();
        if (token.length() < 2 || token.length() > 16) {
            return "";
        }
        if (STOP.contains(token)) {
            return "";
        }
        return token;
    }

    private List<String> splitTokens(String line) {
        if (line == null || line.isBlank()) {
            return List.of();
        }
        return Arrays.stream(line.split("[,，、;；/|\\s]+"))
                .filter(s -> !s.isBlank())
                .toList();
    }

    /** 按词典给 token 归类；归类顺序很重要（证型 > 疾病 > 方剂 > 治法 > 穴位 > 中药 > 食物 > 症状）。 */
    private String classify(String token) {
        if (ZX.contains(token) || token.endsWith("证") || token.endsWith("型")) {
            return "证型";
        }
        if (DISEASES.contains(token) || token.endsWith("病") && token.length() <= 6) {
            return "疾病";
        }
        if (FORMULA_PATTERN.matcher(token).matches() && token.length() >= 3) {
            return "方剂";
        }
        if (METHOD.contains(token)) {
            return "治法";
        }
        if (POINT.contains(token)) {
            return "穴位";
        }
        if (HERB.contains(token)) {
            return "中药";
        }
        if (FOOD.contains(token)) {
            return "食物";
        }
        if (SYMPTOM.contains(token)) {
            return "症状";
        }
        if (token.length() >= 2 && token.length() <= 6
                && (token.endsWith("痛") || token.endsWith("晕") || token.endsWith("胀") || token.endsWith("闷")
                || token.endsWith("悸") || token.endsWith("麻") || token.endsWith("肿") || token.endsWith("汗")
                || token.endsWith("渴") || token.endsWith("鸣") || token.endsWith("冷") || token.endsWith("乏力")
                || token.contains("失眠") || token.contains("多梦") || token.contains("便溏"))) {
            return "症状";
        }
        return null;
    }

    private String diseaseOf(String folder, String content) {
        String head = content.length() > 600 ? content.substring(0, 600) : content;
        if ((folder.contains("高血压") || head.contains("高血压")) && !folder.contains("糖尿病") && !folder.contains("冠心病")) {
            return "高血压";
        }
        if (folder.contains("糖尿病") || (head.contains("糖尿病") && !head.contains("高血压合并"))) {
            return "糖尿病";
        }
        if (folder.contains("冠心病") || head.contains("冠心病") || head.contains("胸痹")) {
            return "冠心病";
        }
        if (head.contains("高血压")) {
            return "高血压";
        }
        return "";
    }

    private String diseaseDesc(String disease) {
        return switch (disease) {
            case "糖尿病" -> "以慢性高血糖为特征的代谢性疾病，中医属“消渴”范畴。";
            case "冠心病" -> "冠状动脉粥样硬化导致心肌缺血缺氧的心脏病，中医属“胸痹”“心痛”范畴。";
            default -> "以体循环动脉压升高为主要表现的心血管综合征，中医多从“眩晕”“头痛”论治。";
        };
    }

    private void addZx(Builder b, String zx, String disease, String overview, String docTitle, String workspace) {
        long diseaseId = b.node(disease, "疾病", diseaseDesc(disease), docTitle, workspace);
        long zxId = b.node(zx, "证型", overview, docTitle, workspace);
        b.edge(diseaseId, zxId, "辨证分型", docTitle);
    }

    /* ==================== 构建器 ==================== */

    private class Builder {
        private final Map<String, Long> ids = new HashMap<>();
        private final Set<String> edgeKeys = new HashSet<>();

        long node(String name, String category, String description, String docTitle, String workspace) {
            String key = name + "|" + category;
            Long existing = ids.get(key);
            if (existing != null) {
                return existing;
            }
            String desc = description == null || description.isBlank()
                    ? defaultDesc(name, category) : description;
            long id = repo.insertNode(name, category, desc, docTitle, workspace, 1);
            if (id <= 0) {
                id = repo.findNodeId(name, category);
            }
            if (id > 0) {
                ids.put(key, id);
            }
            return id;
        }

        void edge(long source, long target, String relation, String docTitle) {
            if (source <= 0 || target <= 0 || source == target) {
                return;
            }
            String key = source + "|" + target + "|" + relation;
            if (!edgeKeys.add(key)) {
                return;
            }
            repo.insertEdge(source, target, relation, docTitle, 1);
        }

        private String defaultDesc(String name, String category) {
            return switch (category) {
                case "疾病" -> "慢性病知识库中的疾病节点：「" + name + "」。";
                case "证型" -> "中医辨证分型：「" + name + "」。";
                case "症状" -> "慢病相关症状或体征：「" + name + "」。";
                case "方剂" -> "中医常用方剂：「" + name + "」。";
                case "中药" -> "常用中药/饮片：「" + name + "」。";
                case "食物" -> "慢病食疗常用食材：「" + name + "」。";
                case "穴位" -> "慢病调护常用穴位：「" + name + "」。";
                default -> "中医治法：「" + name + "」。";
            };
        }
    }
}
