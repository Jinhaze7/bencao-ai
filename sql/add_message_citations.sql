-- 为已部署的旧库补充 chat_message.citations 列（幂等，可重复执行）。
-- 新库无需执行本文件：init_schema.sql 已包含该列。
-- 适用 MySQL 8.0 及以上；为避免依赖“ALTER TABLE ... ADD COLUMN IF NOT EXISTS”
-- （该语法仅 MariaDB 或部分 MySQL 版本支持），改用 information_schema 判断列是否存在。

SET @schema = DATABASE();
SET @exists = (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = @schema
      AND TABLE_NAME = 'chat_message'
      AND COLUMN_NAME = 'citations'
);

SET @ddl = IF(
    @exists = 0,
    'ALTER TABLE `chat_message`
       ADD COLUMN `citations` LONGTEXT NULL
       COMMENT ''结构化引用来源 JSON 数组（知识库/联网来源，按编号排序）''
       AFTER `content`',
    'SELECT ''chat_message.citations 已存在，跳过迁移'' AS note'
);

PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;