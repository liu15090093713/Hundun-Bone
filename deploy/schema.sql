-- hundunChat 数据库结构（仅表结构，不含任何初始数据）
-- 由 file/hundun.sql（去掉数据与 DROP 语句）与 file/share.sql 合并生成，供 MySQL 容器首次启动时自动执行。
-- 全部使用 IF NOT EXISTS：在已有数据的库上重复执行不会删除任何东西。

-- MySQL dump 10.13  Distrib 8.0.41, for Win64 (x86_64)
--
-- Host: 127.0.0.1    Database: fifteen_hundun
-- ------------------------------------------------------
-- Server version	8.0.41

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

--
-- Table structure for table `feedback`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `feedback` (
  `id` int NOT NULL AUTO_INCREMENT,
  `type` varchar(10) DEFAULT NULL COMMENT '反馈类型',
  `text` text COMMENT '反馈内容',
  `user_id` bigint NOT NULL COMMENT '外键-关联的用户id',
  `user_email` varchar(100) DEFAULT NULL COMMENT '冗余字段-用户邮箱',
  `username` varchar(50) DEFAULT NULL COMMENT '冗余字段-用户名',
  `status` tinyint DEFAULT NULL,
  `created_at` datetime DEFAULT NULL,
  `finished_at` datetime DEFAULT NULL,
  `handle_user_id` int DEFAULT NULL COMMENT '处理人的id',
  PRIMARY KEY (`id`),
  KEY `feedback_users_email_fk` (`user_email`),
  KEY `feedback_users_id_fk` (`user_id`),
  CONSTRAINT `feedback_users_id_fk` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `feedback`
--


--
-- Table structure for table `operation_log`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `operation_log` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `operate_user_id` bigint DEFAULT NULL COMMENT '操作人ID',
  `operate_user_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '操作人姓名',
  `operate_type` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '操作类型：新增/修改/删除/查询',
  `module_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '操作模块',
  `ip_address` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '操作IP地址',
  `operate_function_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '操作的方法名',
  `operate_at` datetime DEFAULT NULL COMMENT '操作时间',
  `operate_time` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '操作时长（建议记录为秒/毫秒，如"500ms"）',
  `operate_status` tinyint DEFAULT NULL COMMENT '操作状态：1成功 0失败',
  `executed_sql` text CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '执行的SQL语句',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx_operate_user_id` (`operate_user_id`) USING BTREE,
  KEY `idx_operate_at` (`operate_at`) USING BTREE,
  KEY `idx_module_name` (`module_name`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统操作日志表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `operation_log`
--


--
-- Table structure for table `users`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `users` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `username` varchar(50) NOT NULL,
  `email` varchar(100) DEFAULT NULL,
  `password_hash` varchar(255) NOT NULL,
  `nickname` varchar(50) DEFAULT NULL,
  `avatar_url` varchar(255) DEFAULT NULL,
  `phone` varchar(20) DEFAULT NULL,
  `status` tinyint DEFAULT '1' COMMENT '1-正常 0-禁用',
  `invite_code` varchar(32) DEFAULT NULL COMMENT '管理员邀请码（唯一，普通用户为NULL）',
  `created_at` datetime DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
  `last_login_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `unique_username` (`username`),
  UNIQUE KEY `unique_email` (`email`),
  UNIQUE KEY `unique_phone` (`phone`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `users`
--

/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-04-22 22:30:58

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
