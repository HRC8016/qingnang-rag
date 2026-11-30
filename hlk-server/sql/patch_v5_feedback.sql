-- ============================================================
-- 青囊智答 · 问答反馈闭环
-- 记录“有帮助 / 未解决”反馈，后台可形成知识库补充清单。
-- 在 hlk_kb 库执行一次；CREATE TABLE IF NOT EXISTS 可重复执行。
-- ============================================================
CREATE TABLE IF NOT EXISTS kb_feedback (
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
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '问答反馈';
