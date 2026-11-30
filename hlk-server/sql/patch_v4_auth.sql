-- ============================================================
-- 青囊智答 · 后台登录与默认密码
-- 1) 给 kb_user 增加 password_hash 列（仅首次执行）
-- 2) 把所有现有演示账号的默认密码统一为 123456
--
-- 默认账号 / 默认密码：
--   admin    / 123456
--   doctor01 / 123456
--   nurse01  / 123456
--   guest    / 123456（账号停用，不能登录）
--
-- 注意：ALTER 语句只在 password_hash 列不存在时执行；
-- 若列已存在会报 1060，可直接跳过 ALTER，继续执行下面的 UPDATE。
-- ============================================================
ALTER TABLE kb_user
  ADD COLUMN password_hash VARCHAR(256) NULL COMMENT 'PBKDF2 密码哈希' AFTER status;

UPDATE kb_user
SET password_hash = 'pbkdf2_sha256$120000$Jpb16TstFYtesldVNpcp4A==$yF9Kofw1nf2zy8+agb67hpJH+swX/Uk6x9Gj6VgZjUo='
WHERE username IN ('admin', 'doctor01', 'nurse01', 'guest');
