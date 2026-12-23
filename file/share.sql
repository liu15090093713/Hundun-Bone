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

-- 评论：两层结构。parent_id 为空是一级评论（评论分享本身）；
-- 不为空是对某条一级评论的回复（回复只能挂在一级评论下，不能回复回复）。
-- 软删除（status=0）：一级评论被删除但下面还有回复时，保留一行"评论已删除"占位。
CREATE TABLE IF NOT EXISTS `share_comment` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `share_id` bigint NOT NULL COMMENT '所属分享ID（share.id）',
  `user_id` bigint NOT NULL COMMENT '评论人ID（users.id）',
  `parent_id` bigint DEFAULT NULL COMMENT '被回复的一级评论ID；为空表示一级评论',
  `reply_to_user_id` bigint DEFAULT NULL COMMENT '被回复人的用户ID（仅回复时有值）',
  `content` varchar(500) NOT NULL COMMENT '评论内容，最多500字',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '1-正常 0-已删除',
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '评论时间',
  `updated_at` datetime DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '最后修改时间',
  PRIMARY KEY (`id`),
  KEY `idx_share` (`share_id`, `status`, `id`) USING BTREE,
  KEY `idx_user` (`user_id`, `status`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='分享评论';

-- 用户头像：缩小后的图片（256×256 JPEG）直接存进数据库，和账号数据一起备份。
-- token 是随机地址片段，图片地址 /api/avatar/{token} 不需要登录即可访问，
-- 靠 token 猜不到来保护；换头像时 token 也会换，浏览器不会拿到旧图。
CREATE TABLE IF NOT EXISTS `user_avatar` (
  `user_id` bigint NOT NULL COMMENT '用户ID（users.id），一个用户一张',
  `token` char(32) NOT NULL COMMENT '随机地址片段（32 位十六进制）',
  `content_type` varchar(40) NOT NULL DEFAULT 'image/jpeg' COMMENT '图片格式',
  `data` mediumblob NOT NULL COMMENT '图片内容',
  `updated_at` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`user_id`),
  UNIQUE KEY `uk_token` (`token`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户头像';

-- 站内通知：被赞、被评论、被回复。user_id 是接收人，actor_id 是触发人。
-- 唯一键保证同一个人对同一条内容反复点赞不会重复产生通知；
-- 点赞通知没有评论，comment_id 固定为 0（唯一键里的列不能为 NULL）。
CREATE TABLE IF NOT EXISTS `share_notification` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `user_id` bigint NOT NULL COMMENT '接收人ID（users.id）',
  `type` tinyint NOT NULL COMMENT '1-点赞 2-评论 3-回复',
  `actor_id` bigint NOT NULL COMMENT '触发人ID（users.id）',
  `share_id` bigint NOT NULL COMMENT '所属分享ID（share.id）',
  `comment_id` bigint NOT NULL DEFAULT '0' COMMENT '相关评论ID（share_comment.id）；点赞通知为 0',
  `is_read` tinyint NOT NULL DEFAULT '0' COMMENT '1-已读 0-未读',
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '产生时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_source` (`user_id`, `type`, `actor_id`, `share_id`, `comment_id`) USING BTREE,
  KEY `idx_user_read` (`user_id`, `is_read`, `id`) USING BTREE,
  KEY `idx_share` (`share_id`) USING BTREE,
  KEY `idx_comment` (`comment_id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='分享通知';

-- 分享媒体：图片/视频文件存放在磁盘（uploads 目录），这里只记录归属与元数据。
-- token 是随机地址片段，访问地址 /api/media/{token} 不需要登录（与头像同理）；
-- share_id 为空表示刚上传、还没发布，超过 24 小时会被后台任务清理。
CREATE TABLE IF NOT EXISTS `share_media` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `share_id` bigint DEFAULT NULL COMMENT '所属分享ID（share.id）；为空表示未发布',
  `user_id` bigint NOT NULL COMMENT '上传者ID（users.id）',
  `type` tinyint NOT NULL COMMENT '1-图片 2-视频',
  `token` char(32) NOT NULL COMMENT '随机地址片段（32 位十六进制）',
  `content_type` varchar(40) NOT NULL COMMENT '文件 MIME 类型',
  `file_size` bigint NOT NULL DEFAULT '0' COMMENT '文件大小（字节）',
  `width` int DEFAULT NULL COMMENT '图片宽度（像素）',
  `height` int DEFAULT NULL COMMENT '图片高度（像素）',
  `sort_order` int NOT NULL DEFAULT '0' COMMENT '在分享内的顺序，从 0 开始',
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_token` (`token`),
  KEY `idx_share` (`share_id`, `sort_order`) USING BTREE,
  KEY `idx_user` (`user_id`) USING BTREE,
  KEY `idx_unbound` (`share_id`, `created_at`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='分享媒体';
