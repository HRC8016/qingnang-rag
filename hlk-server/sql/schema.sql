-- 青囊智答 · 后台元数据库
DROP DATABASE IF EXISTS hlk_kb;
CREATE DATABASE hlk_kb DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE hlk_kb;

-- 知识源（对应 AnythingLLM 的 workspace）
CREATE TABLE kb_source (
  id          INT AUTO_INCREMENT PRIMARY KEY,
  name        VARCHAR(64)  NOT NULL COMMENT '知识源名称',
  slug        VARCHAR(64)  NOT NULL COMMENT 'AnythingLLM 工作区 slug',
  doc_count   INT          DEFAULT 0,
  sort        INT          DEFAULT 0,
  status      VARCHAR(16)  DEFAULT '启用',
  created_at  DATETIME     DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT '知识源';

-- 文档台账
CREATE TABLE kb_document (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  source_id     INT           NOT NULL,
  doc_id        VARCHAR(64)   DEFAULT NULL COMMENT 'AnythingLLM 文档 uuid',
  title         VARCHAR(255)  NOT NULL COMMENT '文档名称',
  file_type     VARCHAR(16)   DEFAULT NULL,
  size_kb       DECIMAL(12,2) DEFAULT 0.00,
  doc_status    VARCHAR(16)   DEFAULT '待同步' COMMENT '同步成功/同步中/同步失败/待同步',
  index_status  VARCHAR(16)   DEFAULT '未索引' COMMENT '已索引/未索引',
  docpath       VARCHAR(255)  DEFAULT NULL,
  last_sync_at  DATETIME      DEFAULT NULL,
  created_at    DATETIME      DEFAULT CURRENT_TIMESTAMP,
  KEY idx_source (source_id)
) ENGINE=InnoDB COMMENT '文档台账';

-- 设备型号
CREATE TABLE kb_device_model (
  id          INT AUTO_INCREMENT PRIMARY KEY,
  code        VARCHAR(64)  NOT NULL,
  name        VARCHAR(128) NOT NULL,
  remark      VARCHAR(255) DEFAULT NULL,
  created_at  DATETIME     DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT '设备型号';

-- 知识标识
CREATE TABLE kb_tag (
  id          INT AUTO_INCREMENT PRIMARY KEY,
  name        VARCHAR(64)  NOT NULL,
  color       VARCHAR(32)  DEFAULT 'blue',
  created_at  DATETIME     DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT '知识标识';

-- 同步日志
CREATE TABLE kb_sync_log (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  document_id BIGINT       DEFAULT NULL,
  action      VARCHAR(32)  NOT NULL,
  result      VARCHAR(16)  DEFAULT NULL,
  message     VARCHAR(255) DEFAULT NULL,
  created_at  DATETIME     DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT '同步日志';

-- ================= 初始化数据 =================
INSERT INTO kb_source (name, slug, doc_count, sort) VALUES
('我的工作区',  '7935b779-3c87-4e99-ac72-1e1d2fd997ea', 6, 1),
('高血压知识库','a1ddc048-70aa-4666-aefb-06addc502c39', 6, 2),
('糖尿病知识库','0cc1fca1-f21e-49a8-93e2-7522501ca513', 6, 3),
('冠心病知识库','c23fae9e-00e6-4fb6-ad0b-19ad5f03b7d2', 6, 4);

INSERT INTO kb_document (source_id, title, file_type, size_kb, doc_status, index_status, last_sync_at) VALUES
(1,'高血压中医辨证分型与治法总表.docx','docx',103.50,'同步成功','已索引','2026-06-24 16:11:10'),
(1,'高血压常用方剂配伍速查.pdf','pdf',140.50,'同步成功','已索引','2026-06-24 16:11:10'),
(1,'高血压食疗与穴位调理方案.docx','docx',177.50,'同步成功','已索引','2026-06-24 16:11:10'),
(1,'高血压危象识别与处理流程.docx','docx',214.50,'同步成功','已索引','2026-06-20 09:32:41'),
(1,'高血压患者四季养生要点.docx','docx',251.50,'同步成功','已索引','2026-06-18 14:07:22'),
(1,'高血压合并糖尿病用药注意.docx','docx',288.50,'同步成功','已索引','2026-06-15 10:25:36'),
(2,'糖尿病中医病因病机分析.pdf','pdf',325.50,'同步成功','已索引','2026-06-24 16:11:10'),
(2,'糖尿病分期辨证与用药规律.docx','docx',362.50,'同步成功','已索引','2026-06-12 11:03:18'),
(2,'糖尿病食疗方汇总_v2.docx','docx',399.50,'同步成功','已索引','2026-06-10 15:48:09'),
(2,'糖尿病足中医外治方案.docx','docx',436.50,'同步成功','已索引','2026-06-08 08:56:47'),
(2,'糖尿病周围神经病变调理.docx','docx',473.50,'同步成功','已索引','2026-06-05 17:20:33'),
(2,'糖尿病患者运动处方.docx','docx',510.50,'同步成功','已索引','2026-06-02 09:14:52'),
(3,'冠心病胸痹辨证要点.docx','docx',547.50,'同步成功','已索引','2026-06-24 16:11:10'),
(3,'冠心病常用中成药说明书汇总.pdf','pdf',584.50,'同步成功','已索引','2026-06-20 09:32:41'),
(3,'胸痹心痛病中医诊疗方案.docx','docx',621.50,'同步成功','已索引','2026-06-18 14:07:22'),
(3,'冠心病术后中医调护手册.docx','docx',658.50,'同步成功','已索引','2026-06-15 10:25:36'),
(3,'冠心病心绞痛急救流程.docx','docx',695.50,'同步成功','已索引','2026-06-12 11:03:18'),
(3,'冠心病合并高血压调治.docx','docx',732.50,'同步成功','已索引','2026-06-10 15:48:09'),
(4,'慢性病患者饮食调护手册.pdf','pdf',769.50,'同步成功','已索引','2026-06-24 16:11:10'),
(4,'慢性病四季养生要点.docx','docx',806.50,'同步成功','已索引','2026-06-08 08:56:47'),
(4,'中医药慢病知识库.txt','txt',42.50,'同步成功','已索引','2026-06-05 17:20:33'),
(4,'常见慢病体质辨识量表.docx','docx',879.50,'同步成功','已索引','2026-06-02 09:14:52'),
(4,'中医九种体质调理方案.docx','docx',916.50,'待同步','未索引',NULL),
(4,'慢病患者随访记录模板.docx','docx',953.50,'同步失败','未索引',NULL);

INSERT INTO kb_device_model (code, name, remark) VALUES
('HL-TCM-01','中医体质辨识仪','门诊体质辨识使用'),
('HL-TCM-02','智能舌诊采集仪','舌象采集与辨证辅助'),
('HL-MON-01','多参数健康监测仪','血压/血糖/心率采集'),
('HL-MOX-01','智能艾灸温控仪','灸疗温度控制');

INSERT INTO kb_tag (name, color) VALUES
('高血压','blue'),('糖尿病','green'),('冠心病','orange'),('通用慢病','gray');

INSERT INTO kb_sync_log (document_id, action, result, message) VALUES
(1,'SYNC','SUCCESS','初始化同步成功'),
(24,'SYNC','FAIL','文件解析失败：编码异常');
-- ================= 后台账号（登录必需，原 patch_v2 + patch_v4）=================
CREATE TABLE kb_user (
  id            INT AUTO_INCREMENT PRIMARY KEY,
  username      VARCHAR(50)  NOT NULL UNIQUE COMMENT '登录账号',
  real_name     VARCHAR(50)  NOT NULL COMMENT '姓名',
  role          VARCHAR(30)  NOT NULL COMMENT '角色',
  status        VARCHAR(10)  NOT NULL DEFAULT '启用' COMMENT '启用/停用',
  password_hash VARCHAR(256) NULL COMMENT 'PBKDF2 密码哈希（后台登录）',
  last_login    DATETIME     NULL COMMENT '最近登录',
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='后台账号';

-- 默认账号 / 默认密码见 README：admin / 123456
INSERT INTO kb_user (id, username, real_name, role, status, password_hash, last_login, created_at) VALUES
  (1, 'admin',    '青囊管理员', '超级管理员',   '启用', 'pbkdf2_sha256$120000$Jpb16TstFYtesldVNpcp4A==$yF9Kofw1nf2zy8+agb67hpJH+swX/Uk6x9Gj6VgZjUo=', '2026-11-20 09:12:00', '2026-11-19 22:20:00'),
  (2, 'doctor01', '王中医',     '知识库管理员', '启用', 'pbkdf2_sha256$120000$Jpb16TstFYtesldVNpcp4A==$yF9Kofw1nf2zy8+agb67hpJH+swX/Uk6x9Gj6VgZjUo=', '2026-11-20 08:46:00', '2026-11-19 22:21:00'),
  (3, 'nurse01',  '李护士',     '只读用户',     '启用', 'pbkdf2_sha256$120000$Jpb16TstFYtesldVNpcp4A==$yF9Kofw1nf2zy8+agb67hpJH+swX/Uk6x9Gj6VgZjUo=', '2026-11-19 17:30:00', '2026-11-19 22:22:00'),
  (4, 'guest',    '演示访客',   '只读用户',     '停用', 'pbkdf2_sha256$120000$Jpb16TstFYtesldVNpcp4A==$yF9Kofw1nf2zy8+agb67hpJH+swX/Uk6x9Gj6VgZjUo=', NULL, '2026-11-19 22:23:00');

-- ================= 系统参数（原 patch_v2）=================
CREATE TABLE kb_setting (
  k      VARCHAR(64)  PRIMARY KEY COMMENT '参数键',
  v      VARCHAR(255) NOT NULL    COMMENT '参数值',
  remark VARCHAR(255) NULL        COMMENT '说明'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统参数';

INSERT INTO kb_setting (k, v, remark) VALUES
  ('chunk_size',      '1024',             '文档分片长度（字符）'),
  ('top_n',           '6',                '检索返回条数'),
  ('score_threshold', '0.30',             '相似度阈值'),
  ('temperature',     '0.30',             '生成温度'),
  ('chat_model',      'qwen2.5:7b',       '对话生成模型'),
  ('embed_model',     'qllama/bge-small-zh-v1.5', '向量化模型');

-- ================= 问答历史（原 patch_v3 + patch_v6）=================
CREATE TABLE kb_chat_session (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  title      VARCHAR(200) NOT NULL DEFAULT '新对话' COMMENT '会话标题（默认取首个问题）',
  msg_count  INT NOT NULL DEFAULT 0 COMMENT '消息条数',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_updated (updated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='问答历史会话';

CREATE TABLE kb_chat_message (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  session_id  BIGINT NOT NULL,
  role        VARCHAR(12) NOT NULL COMMENT 'user / assistant',
  content     MEDIUMTEXT NOT NULL,
  image_data  MEDIUMTEXT NULL COMMENT '用户上传图片的压缩缩略图 dataURL',
  image_name  VARCHAR(160) NULL COMMENT '用户上传图片的原始文件名',
  sources     MEDIUMTEXT NULL COMMENT '引用来源 JSON',
  created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_session (session_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='问答消息';

-- ================= 问答反馈（原 patch_v5）=================
CREATE TABLE kb_feedback (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  session_id    BIGINT NULL COMMENT '关联会话 id，可为空',
  question      TEXT NOT NULL COMMENT '用户问题',
  answer        MEDIUMTEXT NULL COMMENT '当时的回答',
  rating        VARCHAR(16) NOT NULL COMMENT 'helpful / not_helpful',
  reason        VARCHAR(500) NULL COMMENT '未解决原因或补充说明',
  sources_json  MEDIUMTEXT NULL COMMENT '当次引用的来源 JSON',
  status        VARCHAR(16) NOT NULL DEFAULT '待处理' COMMENT '待处理 / 已处理',
  created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  handled_at    DATETIME NULL,
  INDEX idx_feedback_status (status),
  INDEX idx_feedback_rating (rating),
  INDEX idx_feedback_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='问答反馈';

-- ================= 知识图谱（原 patch_v7）=================
CREATE TABLE kb_graph_node (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  name        VARCHAR(128) NOT NULL COMMENT '节点名称',
  category    VARCHAR(32)  NOT NULL COMMENT '疾病/证型/症状/方剂/中药/食物/穴位/治法',
  description VARCHAR(1000) DEFAULT NULL COMMENT '节点描述（来自文档概述或规则生成）',
  doc_title   VARCHAR(255) DEFAULT NULL COMMENT '首个来源文档',
  workspace   VARCHAR(64)  DEFAULT NULL COMMENT '来源知识库',
  weight      INT          DEFAULT 1 COMMENT '出现次数/重要度',
  created_at  DATETIME     DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_node_name_cat (name, category)
) ENGINE=InnoDB COMMENT='图谱节点';

CREATE TABLE kb_graph_edge (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  source_id  BIGINT       NOT NULL,
  target_id  BIGINT       NOT NULL,
  relation   VARCHAR(32)  NOT NULL COMMENT '关系类型',
  doc_title  VARCHAR(255) DEFAULT NULL COMMENT '来源文档',
  weight     INT          DEFAULT 1,
  created_at DATETIME     DEFAULT CURRENT_TIMESTAMP,
  KEY idx_edge_src (source_id),
  KEY idx_edge_dst (target_id),
  UNIQUE KEY uk_edge (source_id, target_id, relation)
) ENGINE=InnoDB COMMENT='图谱关系';

CREATE TABLE kb_graph_meta (
  k VARCHAR(64) PRIMARY KEY,
  v TEXT
) ENGINE=InnoDB COMMENT='图谱构建元信息';