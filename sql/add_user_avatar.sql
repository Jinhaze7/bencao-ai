-- 已有数据库的头像字段增量迁移。先选中与应用 DB_URL 相同的数据库。
-- 只增加可空字段，不修改现有账号数据；可重复执行。
SET @avatar_column_exists = (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user' AND COLUMN_NAME = 'avatar_url'
);
SET @avatar_migration = IF(@avatar_column_exists = 0,
    'ALTER TABLE `user` ADD COLUMN `avatar_url` VARCHAR(2048) NULL DEFAULT NULL COMMENT ''用户头像图片地址，未设置时使用默认头像''',
    'SELECT ''avatar_url already exists'' AS migration_status');
PREPARE avatar_statement FROM @avatar_migration;
EXECUTE avatar_statement;
DEALLOCATE PREPARE avatar_statement;
