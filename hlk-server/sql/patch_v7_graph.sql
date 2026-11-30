-- 青囊智答 · 知识图谱表
-- 节点/关系从「知识库源文档」按规则抽取，重建时整表刷新。
USE hlk_kb;

CREATE TABLE IF NOT EXISTS kb_graph_node (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  name        VARCHAR(128) NOT NULL COMMENT '节点名称',
  category    VARCHAR(32)  NOT NULL COMMENT '疾病/证型/症状/方剂/中药/食物/穴位/治法',
  description VARCHAR(1000) DEFAULT NULL COMMENT '节点描述（来自文档概述或规则生成）',
  doc_title   VARCHAR(255) DEFAULT NULL COMMENT '首个来源文档',
  workspace   VARCHAR(64)  DEFAULT NULL COMMENT '来源知识库',
  weight      INT          DEFAULT 1 COMMENT '出现次数/重要度',
  created_at  DATETIME     DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_node_name_cat (name, category)
) ENGINE=InnoDB COMMENT '图谱节点';

CREATE TABLE IF NOT EXISTS kb_graph_edge (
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
) ENGINE=InnoDB COMMENT '图谱关系';

CREATE TABLE IF NOT EXISTS kb_graph_meta (
  k VARCHAR(64) PRIMARY KEY,
  v TEXT
) ENGINE=InnoDB COMMENT '图谱构建元信息';
