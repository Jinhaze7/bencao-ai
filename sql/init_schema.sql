-- 业务表手动初始化脚本（MySQL 8.0.16及以上）。
-- 在应用实际连接的空数据库中手动执行；应用启动不会检查或执行本文件。
CREATE TABLE `user` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    `username` VARCHAR(64) NOT NULL COMMENT '用户名，仅用于展示，不用于登录，可重复',
    `email` VARCHAR(254) NOT NULL COMMENT '邮箱，用于注册验证和登录，不可重复',
    `password_hash` VARCHAR(255) NOT NULL COMMENT 'BCrypt密码哈希，禁止保存明文密码',
    `avatar_url` VARCHAR(2048) NULL DEFAULT NULL COMMENT '用户头像图片地址，未设置时使用默认头像',
    `role` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '角色：0普通用户，1超级管理员，2普通管理员',
    `status` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '状态：0正常，1禁用',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后修改时间',
    `super_admin_guard` TINYINT GENERATED ALWAYS AS
        (CASE WHEN `role` = 1 THEN 1 ELSE NULL END) STORED COMMENT '超级管理员唯一约束辅助字段',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_email` (`email`),
    UNIQUE KEY `uk_user_single_super_admin` (`super_admin_guard`),
    CONSTRAINT `ck_user_role` CHECK (`role` IN (0, 1, 2)),
    CONSTRAINT `ck_user_status` CHECK (`status` IN (0, 1)),
    CONSTRAINT `ck_super_admin_active` CHECK (`role` <> 1 OR `status` = 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户表';

CREATE TABLE `chat_conversation` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '对话ID，与登录Session ID无关',
    `user_id` BIGINT UNSIGNED NOT NULL COMMENT '所属用户ID',
    `title` VARCHAR(200) NOT NULL DEFAULT '新对话' COMMENT '对话标题',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最近活动时间',
    PRIMARY KEY (`id`),
    KEY `idx_conversation_user_updated` (`user_id`, `updated_at`, `id`),
    CONSTRAINT `fk_conversation_user` FOREIGN KEY (`user_id`) REFERENCES `user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='历史对话表';

CREATE TABLE `chat_message` (
    `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '消息ID',
    `conversation_id` BIGINT UNSIGNED NOT NULL COMMENT '所属对话ID',
    `seq_no` INT UNSIGNED NOT NULL COMMENT '对话内的消息序号，从1开始',
    `role` VARCHAR(16) NOT NULL COMMENT '消息角色：user用户消息，assistant助手回复',
    `content` LONGTEXT NOT NULL COMMENT '消息正文',
    `citations` LONGTEXT NULL COMMENT '结构化引用来源 JSON 数组（知识库/联网来源，按编号排序）',
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_message_conversation_seq` (`conversation_id`, `seq_no`),
    CONSTRAINT `fk_message_conversation` FOREIGN KEY (`conversation_id`)
        REFERENCES `chat_conversation` (`id`) ON DELETE CASCADE,
    CONSTRAINT `ck_message_role` CHECK (`role` IN ('user', 'assistant')),
    CONSTRAINT `ck_message_seq` CHECK (`seq_no` > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='对话消息表';

CREATE TABLE `rag_document` (
    `id` CHAR(36) NOT NULL COMMENT '文档 UUID，与向量库中的 document_id 对应',
    `name` VARCHAR(200) NOT NULL COMMENT '原始文件名',
    `embedding_model` VARCHAR(200) NOT NULL,
    `embedding_base_url` VARCHAR(1024) NOT NULL,
    `embedding_dimensions` INT NOT NULL,
    `chunk_count` INT NOT NULL,
    `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (`id`),
    KEY `idx_rag_document_embedding_config` (`embedding_model`, `embedding_dimensions`),
    CONSTRAINT `ck_rag_document_dimensions` CHECK (`embedding_dimensions` > 0),
    CONSTRAINT `ck_rag_document_chunk_count` CHECK (`chunk_count` > 0 AND `chunk_count` <= 256)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='RAG 文档元数据（业务库）';

CREATE TABLE `rag_chunk` (
    `document_id` CHAR(36) NOT NULL,
    `chunk_number` INT NOT NULL,
    `content` LONGTEXT NOT NULL COMMENT '分块正文，仅存储在 MySQL',
    PRIMARY KEY (`document_id`, `chunk_number`),
    CONSTRAINT `fk_rag_chunk_document` FOREIGN KEY (`document_id`)
        REFERENCES `rag_document` (`id`) ON DELETE CASCADE,
    CONSTRAINT `ck_rag_chunk_number` CHECK (`chunk_number` > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='RAG 文档分块正文（业务库）';

