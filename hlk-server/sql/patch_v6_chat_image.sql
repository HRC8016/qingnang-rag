-- ============================================================
-- 图片问答历史（在已有数据库上执行一次）
-- 只保存压缩后的缩略图，不保存原图；缩略图仅用于历史回看。
-- ============================================================
ALTER TABLE kb_chat_message
  ADD COLUMN image_data MEDIUMTEXT NULL COMMENT '用户上传图片的压缩缩略图 dataURL' AFTER content,
  ADD COLUMN image_name VARCHAR(160) NULL COMMENT '用户上传图片的原始文件名' AFTER image_data;
