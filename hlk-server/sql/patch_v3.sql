-- ============================================================
-- 问答历史会话（幂等脚本，可重复执行）
-- ============================================================
CREATE TABLE IF NOT EXISTS kb_chat_session (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  title      VARCHAR(200) NOT NULL DEFAULT '新对话' COMMENT '会话标题（默认取首个问题）',
  msg_count  INT NOT NULL DEFAULT 0 COMMENT '消息条数',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_updated (updated_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '问答历史会话';

CREATE TABLE IF NOT EXISTS kb_chat_message (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  session_id  BIGINT NOT NULL,
  role        VARCHAR(12) NOT NULL COMMENT 'user / assistant',
  content     MEDIUMTEXT NOT NULL,
  image_data  MEDIUMTEXT NULL COMMENT '用户上传图片的压缩缩略图 dataURL',
  image_name  VARCHAR(160) NULL COMMENT '用户上传图片的原始文件名',
  sources     MEDIUMTEXT NULL COMMENT '引用来源 JSON',
  created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_session (session_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '问答消息';
