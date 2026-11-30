-- ============================================================
-- 系统管理 / 基础设施 / 报表 / 测试 模块所需表（幂等脚本，可重复执行）
-- ============================================================
CREATE TABLE IF NOT EXISTS kb_user (
  id         INT AUTO_INCREMENT PRIMARY KEY,
  username   VARCHAR(50)  NOT NULL UNIQUE COMMENT '登录账号',
  real_name  VARCHAR(50)  NOT NULL COMMENT '姓名',
  role       VARCHAR(30)  NOT NULL COMMENT '角色',
  status     VARCHAR(10)  NOT NULL DEFAULT '启用' COMMENT '启用/停用',
  password_hash VARCHAR(256) NULL COMMENT 'PBKDF2 密码哈希（后台登录）',
  last_login DATETIME     NULL COMMENT '最近登录',
  created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '后台账号';

INSERT IGNORE INTO kb_user (id, username, real_name, role, status, password_hash, last_login, created_at) VALUES
  (1, 'admin',    '青囊管理员', '超级管理员',   '启用', 'pbkdf2_sha256$120000$Jpb16TstFYtesldVNpcp4A==$yF9Kofw1nf2zy8+agb67hpJH+swX/Uk6x9Gj6VgZjUo=', '2026-11-20 09:12:00', '2026-11-19 22:20:00'),
  (2, 'doctor01', '王中医',   '知识库管理员', '启用', 'pbkdf2_sha256$120000$Jpb16TstFYtesldVNpcp4A==$yF9Kofw1nf2zy8+agb67hpJH+swX/Uk6x9Gj6VgZjUo=', '2026-11-20 08:46:00', '2026-11-19 22:21:00'),
  (3, 'nurse01',  '李护士',   '只读用户',     '启用', 'pbkdf2_sha256$120000$Jpb16TstFYtesldVNpcp4A==$yF9Kofw1nf2zy8+agb67hpJH+swX/Uk6x9Gj6VgZjUo=', '2026-11-19 17:30:00', '2026-11-19 22:22:00'),
  (4, 'guest',    '演示访客', '只读用户',     '停用', 'pbkdf2_sha256$120000$Jpb16TstFYtesldVNpcp4A==$yF9Kofw1nf2zy8+agb67hpJH+swX/Uk6x9Gj6VgZjUo=', NULL,                  '2026-11-19 22:23:00');

CREATE TABLE IF NOT EXISTS kb_setting (
  k      VARCHAR(64)  PRIMARY KEY COMMENT '参数键',
  v      VARCHAR(255) NOT NULL    COMMENT '参数值',
  remark VARCHAR(255) NULL        COMMENT '说明'
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '系统参数';

INSERT IGNORE INTO kb_setting (k, v, remark) VALUES
  ('chunk_size',      '1024',           '文档分片长度（字符）'),
  ('top_n',           '6',              '检索返回条数'),
  ('score_threshold', '0.30',           '相似度阈值'),
  ('temperature',     '0.30',           '生成温度'),
  ('chat_model',      'qwen2.5:7b',     '对话生成模型'),
  ('embed_model',     'nomic-embed-text', '向量化模型');
