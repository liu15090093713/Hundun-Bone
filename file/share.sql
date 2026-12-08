-- 分享功能建表语句（在已导入 file/hundun.sql 的数据库上执行一次）
-- 约定：删除为软删除（status=0），数据保留，管理员可恢复。

CREATE TABLE IF NOT EXISTS `share` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `user_id` bigint NOT NULL COMMENT '发布者ID（users.id）',
  `type` tinyint NOT NULL DEFAULT '1' COMMENT '1-链接分享 2-纯文字',
  `url` varchar(2048) COLLATE utf8mb4_bin DEFAULT NULL COMMENT '链接（type=1 时必填）',
  `title` varchar(300) DEFAULT NULL COMMENT '链接标题（自动抓取，可修改）',
  `summary` varchar(500) DEFAULT NULL COMMENT '链接简介（自动抓取，可修改）',
  `content` text COMMENT '推荐语（type=1，最多500字）或正文（type=2，最多2000字）',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '1-正常 0-已删除',
  `like_count` int NOT NULL DEFAULT '0' COMMENT '点赞数（冗余计数）',
  `deleted_at` datetime DEFAULT NULL COMMENT '删除时间',
  `deleted_by` bigint DEFAULT NULL COMMENT '执行删除的用户ID',
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '发布时间',
  `updated_at` datetime DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  PRIMARY KEY (`id`),
  KEY `idx_feed` (`status`, `created_at`, `id`) USING BTREE,
  KEY `idx_user_feed` (`user_id`, `status`, `created_at`) USING BTREE,
  KEY `idx_deleted` (`status`, `deleted_at`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='分享';

-- 说明：与仓库现有表保持一致，不建外键。users.user_id 的一致性由应用层保证；
-- 用户被物理删除后，其分享因 JOIN 不到作者而不再出现在列表中（数据仍在表里）。

CREATE TABLE IF NOT EXISTS `share_like` (
  `share_id` bigint NOT NULL COMMENT '分享ID',
  `user_id` bigint NOT NULL COMMENT '点赞用户ID',
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '点赞时间',
  PRIMARY KEY (`share_id`, `user_id`),
  KEY `idx_user` (`user_id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='分享点赞';

CREATE TABLE IF NOT EXISTS `share_favorite` (
  `share_id` bigint NOT NULL COMMENT '分享ID',
  `user_id` bigint NOT NULL COMMENT '收藏用户ID',
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
  PRIMARY KEY (`share_id`, `user_id`),
  KEY `idx_user_time` (`user_id`, `created_at`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='分享收藏';
