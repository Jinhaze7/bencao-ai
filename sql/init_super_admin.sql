-- 超级管理员手动初始化脚本（MySQL 8.0.16及以上）。
-- 先手动执行sql/init_schema.sql创建user等业务表，再在同一个数据库中执行本文件。
-- 应用启动不会检查或执行本文件。
--
-- 初始登录邮箱：admin@example.com
-- 初始登录密码：ScopeAdmin!2026
-- 可在执行前修改下面的用户名、邮箱和BCrypt密码哈希。
-- 密码哈希必须是与应用兼容的BCrypt结果，不能填写明文密码或MySQL的SHA2/PASSWORD结果。

SET @super_admin_username = '超级管理员';
SET @super_admin_email = 'admin@example.com';
SET @super_admin_password_hash = '$2a$10$rijhL8ETHKyjfruJetBKjuF9mWrdXD17qahwGWfNw3ELeLqckYUje';

-- 已存在超级管理员时跳过，不覆盖账号、密码或状态。
-- 若邮箱已被普通用户或普通管理员占用，唯一邮箱约束会报错，不会将该账号升级为超管。
-- 并发初始化时，user表的超级管理员唯一索引仍保证最多一个超级管理员。
INSERT INTO `user` (`username`, `email`, `password_hash`, `role`, `status`)
SELECT TRIM(@super_admin_username), LOWER(TRIM(@super_admin_email)), @super_admin_password_hash, 1, 0
WHERE NOT EXISTS (SELECT 1 FROM `user` WHERE `role` = 1);

-- 显示最终的超级管理员信息，不输出密码哈希。
SELECT `id`, `username`, `email`, `role`, `status`
FROM `user`
WHERE `role` = 1;
