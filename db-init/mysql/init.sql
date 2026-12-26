-- =============================================================================
-- GdeiAssistant MySQL 初始化脚本（MySQL 8.0 兼容，三库融合版）
-- 融合旧版 gdeiassistant / gdeiassistant_data / gdeiassistant_log 结构；
-- 含完整黄页、公告/专题阅读、user/ershou/lostandfound/express/photograph 等 Mock 数据。
-- 字符集统一 utf8mb4，NOT NULL 与默认值已按 MySQL 8.0 严格模式校验。
-- 执行: mysql -u root -p < init.sql  或由 Docker /docker-entrypoint-initdb.d 自动执行
-- 旧版 SQL 融合说明见同目录 MERGE_LEGACY.md；日志表迁 MongoDB 建议见该文档。
-- =============================================================================
SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

CREATE DATABASE IF NOT EXISTS gdeiassistant CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS gdeiassistant_data CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS gdeiassistant_log CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE gdeiassistant;

CREATE TABLE IF NOT EXISTS `campus_school` (
  `school_id` varchar(8) NOT NULL, `auth` varchar(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `name` varchar(128) NOT NULL, `host` varchar(253) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `port` smallint unsigned DEFAULT NULL, `tls` tinyint(1) NOT NULL DEFAULT 1, `path_prefix` varchar(128) DEFAULT NULL, `login_variant` varchar(16) DEFAULT NULL,
  `enabled` tinyint(1) NOT NULL DEFAULT 0, `generation` bigint NOT NULL DEFAULT 1,
  `managed` tinyint(1) NOT NULL DEFAULT 0, `probe_failures` int NOT NULL DEFAULT 0,
  `first_failure_at` datetime(3) DEFAULT NULL, `last_pass_at` datetime(3) DEFAULT NULL,
  `next_probe_at` datetime(3) DEFAULT NULL, `last_result` varchar(32) DEFAULT NULL,
  `login_failures` int NOT NULL DEFAULT 0, `last_login_failure_at` datetime(3) DEFAULT NULL,
  `origin` varchar(16) DEFAULT NULL, `created_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `effective_port` smallint unsigned AS (COALESCE(`port`, IF(`tls`, 443, 80))) STORED,
  `prefix_key` varchar(128) CHARACTER SET ascii COLLATE ascii_bin AS (COALESCE(`path_prefix`, '')) STORED,
  PRIMARY KEY (`school_id`), KEY `idx_school_due` (`managed`, `next_probe_at`, `school_id`),
  UNIQUE KEY `uk_campus_installation` (`auth`, `host`, `effective_port`, `tls`, `prefix_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='适配器学校目录';
CREATE TABLE IF NOT EXISTS `campus_school_domain` ( `domain` varchar(70) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `name` varchar(128) NOT NULL, `seen_at` datetime NOT NULL, PRIMARY KEY (`domain`) ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- announcement 使用 gdeiassistant_data 库中的结构，避免在 app 库重复建表造成配置歧义。

-- ----------------------------
-- Table structure for authentication
-- ----------------------------
DROP TABLE IF EXISTS `authentication`;
CREATE TABLE `authentication` (
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `type` tinyint(1) NOT NULL,
  `number` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `name` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
  `gmt_create` datetime NOT NULL,
  `gmt_modified` datetime NOT NULL,
  PRIMARY KEY (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Table structure for cet
-- ----------------------------
DROP TABLE IF EXISTS `cet`;
CREATE TABLE `cet` (
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '用户名',
  `number` bigint DEFAULT NULL COMMENT '四六级准考证号',
  PRIMARY KEY (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Table structure for dating_pick
-- ----------------------------
DROP TABLE IF EXISTS `dating_pick`;
CREATE TABLE `dating_pick` (
  `pick_id` int NOT NULL AUTO_INCREMENT COMMENT '撩一下编号ID',
  `profile_id` int NOT NULL COMMENT '卖室友信息编号ID',
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '用户名',
  `content` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '撩一下内容',
  `state` tinyint(1) NOT NULL COMMENT '状态',
  PRIMARY KEY (`pick_id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Table structure for dating_profile
-- ----------------------------
DROP TABLE IF EXISTS `dating_profile`;
CREATE TABLE `dating_profile` (
  `profile_id` int NOT NULL AUTO_INCREMENT COMMENT '卖室友信息编号ID',
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '用户名',
  `nickname` varchar(15) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '昵称',
  `area` tinyint(1) NOT NULL COMMENT '地区',
  `grade` tinyint(1) NOT NULL COMMENT '年级',
  `faculty` varchar(12) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '院系',
  `hometown` varchar(10) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '家乡',
  `content` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '交友宣言',
  `qq` varchar(15) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT 'QQ号',
  `wechat` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '微信号',
  `state` tinyint(1) NOT NULL COMMENT '状态',
  PRIMARY KEY (`profile_id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Table structure for delivery_order
-- ----------------------------
DROP TABLE IF EXISTS `delivery_order`;
CREATE TABLE `delivery_order` (
  `order_id` int NOT NULL AUTO_INCREMENT COMMENT '订单主键ID',
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '下单者用户名',
  `order_time` datetime NOT NULL COMMENT '下单时间',
  `name` varchar(10) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '任务名称',
  `number` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '取件码，可为空字符串',
  `phone` varchar(11) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '手机号码',
  `price` decimal(6,2) NOT NULL COMMENT '报酬',
  `company` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '取件地点',
  `address` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '地址',
  `state` tinyint(1) NOT NULL COMMENT '订单状态',
  `remarks` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '备注',
  KEY `idx_delivery_feed` (`state`,`order_time` DESC,`order_id` DESC),
  KEY `idx_delivery_owner` (`username`,`order_id` DESC),
  PRIMARY KEY (`order_id`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Records of delivery_order
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for delivery_trade
-- ----------------------------
DROP TABLE IF EXISTS `delivery_trade`;
CREATE TABLE `delivery_trade` (
  `trade_id` int NOT NULL AUTO_INCREMENT COMMENT '交易主键ID',
  `order_id` int NOT NULL COMMENT '订单ID',
  `create_time` datetime NOT NULL COMMENT '创建时间',
  `username` varchar(24) NOT NULL COMMENT '接单者用户名',
  `state` tinyint(1) NOT NULL COMMENT '状态',
  UNIQUE KEY `uk_delivery_trade_order` (`order_id`),
  KEY `idx_delivery_trade_owner` (`username`,`create_time` DESC,`trade_id` DESC),
  CONSTRAINT `fk_delivery_trade_order` FOREIGN KEY (`order_id`) REFERENCES `delivery_order` (`order_id`) ON DELETE RESTRICT,
  PRIMARY KEY (`trade_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE utf8mb4_unicode_ci;

-- ----------------------------
-- Records of delivery_trade
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for email
-- ----------------------------
DROP TABLE IF EXISTS `email`;
CREATE TABLE `email` (
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '用户名',
  `email` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '电子邮件地址（AES加密存储）',
  `gmt_create` datetime NOT NULL COMMENT '记录创建时间',
  `gmt_modified` datetime NOT NULL COMMENT '记录更新时间',
  PRIMARY KEY (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ----------------------------
-- Records of email
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for interaction_notification
-- ----------------------------
DROP TABLE IF EXISTS `interaction_notification`;
CREATE TABLE `interaction_notification` (
  `notification_id` bigint NOT NULL AUTO_INCREMENT COMMENT '统一互动通知ID',
  `module` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '模块',
  `type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '通知类型',
  `receiver_username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '接收者用户名',
  `actor_username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin DEFAULT NULL COMMENT '触发者用户名',
  `target_id` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin DEFAULT NULL COMMENT '主目标ID',
  `target_sub_id` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin DEFAULT NULL COMMENT '子目标ID',
  `target_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin DEFAULT NULL COMMENT '目标类型',
  `title` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '通知标题',
  `content` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '通知内容',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `is_read` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否已读',
  PRIMARY KEY (`notification_id`),
  KEY `idx_interaction_notification_receiver_time` (`receiver_username`,`create_time`,`notification_id`),
  KEY `idx_interaction_notification_receiver_read` (`receiver_username`,`is_read`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Records of interaction_notification
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for ershou
-- ----------------------------
DROP TABLE IF EXISTS `ershou`;
CREATE TABLE `ershou` (
  `id` int unsigned NOT NULL AUTO_INCREMENT COMMENT '二手交易信息编号ID',
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '用户名',
  `name` varchar(25) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '商品名',
  `description` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '商品描述',
  `price` decimal(6,2) NOT NULL COMMENT '商品价格',
  `location` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '交易地点',
  `type` tinyint NOT NULL COMMENT '商品类型',
  `qq` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT 'QQ号（选填，与手机至少填一种）',
  `phone` varchar(11) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '手机号',
  `state` tinyint(1) NOT NULL COMMENT '状态',
  `publish_time` datetime NOT NULL COMMENT '发布时间',
  PRIMARY KEY (`id`),
  -- idx_ershou_state_id: enables an index range scan on state=1 for list/keyword queries.
  -- For keyword LIKE '%kw%' queries, MySQL uses this index to first narrow the scan to
  -- state=1 rows ordered by id DESC, then applies the LIKE filter on that subset.
  -- This is significantly cheaper than a full-table scan when state=1 is a minority.
  KEY `idx_ershou_state_id` (`state`, `id` DESC) COMMENT '支持 state=1 分页列表查询及关键词缩小扫描范围',
  KEY `idx_ershou_type_state_id` (`type`, `state`, `id` DESC) COMMENT '支持按类型分页查询',
  KEY `idx_ershou_username` (`username`) COMMENT '支持个人商品查询'
  -- NOTE: FULLTEXT keyword search (WITH PARSER ngram for Chinese) is the preferred long-term
  -- solution but requires: (1) MySQL InnoDB with ngram plugin enabled, (2) migrating mapper
  -- tests away from H2 which lacks MATCH...AGAINST support, (3) verifying minimum token
  -- size (innodb_ft_min_token_size=2) in production. Tracked as a separate migration task.
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Records of ershou
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for express
-- ----------------------------
DROP TABLE IF EXISTS `express`;
CREATE TABLE `express` (
  `id` int NOT NULL AUTO_INCREMENT COMMENT '表白信息ID',
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '发布者用户名',
  `nickname` varchar(10) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '表白者昵称',
  `realname` varchar(10) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin DEFAULT NULL COMMENT '表白者真实姓名',
  `self_gender` tinyint(1) NOT NULL COMMENT '表白者性别',
  `name` varchar(10) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '被表白者昵称',
  `content` varchar(250) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '表白内容',
  `person_gender` tinyint(1) NOT NULL COMMENT '被表白者性别',
  `publish_time` datetime NOT NULL COMMENT '表白信息发布时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Records of express
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for express_comment
-- ----------------------------
DROP TABLE IF EXISTS `express_comment`;
CREATE TABLE `express_comment` (
  `id` int NOT NULL AUTO_INCREMENT COMMENT '表白评论信息ID',
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '评论者用户名',
  `express_id` int NOT NULL COMMENT '表白信息ID',
  `comment` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '表白评论',
  `publish_time` datetime NOT NULL COMMENT '表白评论发布时间',
  KEY `idx_express_comment_parent` (`express_id`,`id`),
  CONSTRAINT `fk_express_comment_parent` FOREIGN KEY (`express_id`) REFERENCES `express` (`id`) ON DELETE CASCADE,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=7 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Records of express_comment
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for express_guess
-- ----------------------------
DROP TABLE IF EXISTS `express_guess`;
CREATE TABLE `express_guess` (
  `id` int NOT NULL AUTO_INCREMENT COMMENT '表白猜一下信息ID',
  `express_id` int NOT NULL COMMENT '表白信息ID',
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '猜一下记录提交者用户名',
  `result` tinyint(1) NOT NULL COMMENT '猜一下结果，1为正确，0为错误',
  `create_time` datetime NOT NULL COMMENT '猜一下记录创建时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=17 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Records of express_guess
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for express_like
-- ----------------------------
DROP TABLE IF EXISTS `express_like`;
CREATE TABLE `express_like` (
  `id` int NOT NULL AUTO_INCREMENT COMMENT '表白点赞ID',
  `express_id` int NOT NULL COMMENT '表白信息ID',
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '点赞者用户名',
  `create_time` datetime NOT NULL COMMENT '点赞记录创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_express_like_express_user` (`express_id`,`username`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Records of express_like
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for introduction
-- ----------------------------
DROP TABLE IF EXISTS `introduction`;
CREATE TABLE `introduction` (
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '用户名',
  `introduction` varchar(80) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '个人简介内容',
  PRIMARY KEY (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Records of introduction
-- ----------------------------
BEGIN;
INSERT INTO `introduction` (`username`, `introduction`) VALUES ('gdeiassistant', NULL);
COMMIT;

-- ----------------------------
-- Table structure for lostandfound
-- ----------------------------
DROP TABLE IF EXISTS `lostandfound`;
CREATE TABLE `lostandfound` (
  `id` int unsigned NOT NULL AUTO_INCREMENT COMMENT '失物招领信息编号ID',
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '用户名',
  `name` varchar(25) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '物品名称',
  `description` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '物品描述',
  `location` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '遗失地点',
  `item_type` tinyint NOT NULL COMMENT '物品类型',
  `lost_type` tinyint(1) NOT NULL COMMENT '寻主/寻物类型',
  `qq` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT 'QQ号',
  `wechat` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '微信号',
  `phone` varchar(11) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '手机号',
  `state` tinyint(1) NOT NULL COMMENT '状态',
  `publish_time` datetime NOT NULL COMMENT '发布时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Records of lostandfound
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for phone
-- ----------------------------
DROP TABLE IF EXISTS `phone`;
CREATE TABLE `phone` (
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '用户名',
  `code` smallint NOT NULL COMMENT '国际区号',
  `phone` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '手机号（AES加密存储）',
  `gmt_create` datetime NOT NULL COMMENT '记录创建时间',
  `gmt_modified` datetime NOT NULL COMMENT '记录更新时间',
  PRIMARY KEY (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- ----------------------------
-- Records of phone
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for photograph
-- ----------------------------
DROP TABLE IF EXISTS `photograph`;
CREATE TABLE `photograph` (
  `id` int NOT NULL AUTO_INCREMENT COMMENT '照片信息ID',
  `title` varchar(25) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '照片信息标题',
  `count` tinyint NOT NULL COMMENT '照片信息图片数量',
  `content` varchar(150) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin DEFAULT NULL COMMENT '照片信息描述内容',
  `type` tinyint(1) NOT NULL COMMENT '照片信息类型',
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '发布者用户名',
  `create_time` datetime NOT NULL COMMENT '照片信息发布时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Records of photograph
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for photograph_comment
-- ----------------------------
DROP TABLE IF EXISTS `photograph_comment`;
CREATE TABLE `photograph_comment` (
  `comment_id` int NOT NULL AUTO_INCREMENT COMMENT '照片评论ID',
  `photo_id` int NOT NULL COMMENT '照片信息ID',
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '评论者用户名',
  `comment` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '评论内容',
  `create_time` datetime NOT NULL COMMENT '评论信息发布时间',
  KEY `idx_photograph_comment_parent` (`photo_id`,`comment_id`),
  CONSTRAINT `fk_photograph_comment_parent` FOREIGN KEY (`photo_id`) REFERENCES `photograph` (`id`) ON DELETE CASCADE,
  PRIMARY KEY (`comment_id`)
) ENGINE=InnoDB AUTO_INCREMENT=7 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Records of photograph_comment
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for photograph_like
-- ----------------------------
DROP TABLE IF EXISTS `photograph_like`;
CREATE TABLE `photograph_like` (
  `like_id` int NOT NULL AUTO_INCREMENT COMMENT '照片点赞记录ID',
  `photo_id` int NOT NULL COMMENT '照片信息ID',
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '点赞者用户名',
  `create_time` datetime NOT NULL COMMENT '点赞时间',
  PRIMARY KEY (`like_id`),
  UNIQUE KEY `uk_photograph_like_photo_user` (`photo_id`,`username`)
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Records of photograph_like
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for privacy
-- ----------------------------
DROP TABLE IF EXISTS `privacy`;
CREATE TABLE `privacy` (
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '用户名',
  `is_location_open` tinyint(1) DEFAULT NULL COMMENT '公开国家/地区',
  `is_hometown_open` tinyint(1) DEFAULT NULL COMMENT '公开家乡',
  `is_introduction_open` tinyint(1) DEFAULT NULL COMMENT '公开个人简介',
  `is_faculty_open` tinyint(1) DEFAULT NULL COMMENT '公开院系',
  `is_major_open` tinyint(1) DEFAULT NULL COMMENT '公开专业',
  `is_enrollment_open` tinyint(1) DEFAULT NULL COMMENT '公开入学年份',
  `is_age_open` tinyint(1) DEFAULT NULL COMMENT '公开年龄',
  `is_cache_allow` tinyint(1) DEFAULT NULL COMMENT '使用教务缓存',
  `is_quick_auth_allow` tinyint(1) DEFAULT NULL COMMENT '允许快速认证复用校园凭证',
  `is_robots_index_allow` tinyint(1) DEFAULT NULL COMMENT '允许搜索引擎收录',
  `dm_policy` varchar(16) NOT NULL DEFAULT 'MUTUAL' COMMENT '私信接收策略 ALL/FOLLOWING/MUTUAL/NONE',
  PRIMARY KEY (`username`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin ROW_FORMAT=DYNAMIC;

-- ----------------------------
-- Records of privacy
-- ----------------------------
BEGIN;
INSERT INTO `privacy` (`username`, `is_location_open`, `is_hometown_open`, `is_introduction_open`, `is_faculty_open`, `is_major_open`, `is_enrollment_open`, `is_age_open`, `is_cache_allow`, `is_quick_auth_allow`, `is_robots_index_allow`, `dm_policy`) VALUES
('gdeiassistant', 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 'MUTUAL');
COMMIT;

-- ----------------------------
-- Table structure for campus_credential_consent
-- ----------------------------
DROP TABLE IF EXISTS `campus_credential_consent`;
CREATE TABLE `campus_credential_consent` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '校园凭证授权记录ID',
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '用户名',
  `consent_type` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '授权类型',
  `policy_date` date DEFAULT NULL COMMENT '政策版本日期',
  `effective_date` date DEFAULT NULL COMMENT '生效日期',
  `scene` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '授权场景',
  `consented_at` datetime NOT NULL COMMENT '授权时间',
  `revoked_at` datetime DEFAULT NULL COMMENT '撤回时间',
  `revoked_reason` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '撤回原因',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_ccc_username_type_revoked` (`username`,`consent_type`,`revoked_at`),
  KEY `idx_ccc_username_type_consented` (`username`,`consent_type`,`consented_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='校园凭证授权留痕';

-- ----------------------------
-- Records of campus_credential_consent
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for profile
-- ----------------------------
DROP TABLE IF EXISTS `profile`;
CREATE TABLE `profile` (
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '用户名',
  `nickname` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '昵称',
  `birthday` date DEFAULT NULL COMMENT '生日',
  `degree` tinyint(1) DEFAULT NULL COMMENT '学历',
  `faculty` tinyint(1) DEFAULT NULL COMMENT '院系',
  `profession` tinyint(1) DEFAULT NULL COMMENT '职业',
  `major` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '专业',
  `location_region` varchar(5) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '所在地国家/地区',
  `location_state` varchar(5) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '所在地省份/州',
  `location_city` varchar(5) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '所在地城市',
  `hometown_region` varchar(5) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin DEFAULT NULL COMMENT '家乡国家/地区',
  `hometown_state` varchar(5) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin DEFAULT NULL COMMENT '家乡省份/州',
  `hometown_city` varchar(5) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin DEFAULT NULL COMMENT '家乡城市',
  `enrollment` int DEFAULT NULL COMMENT '入学年份',
  `primary_school` varchar(45) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '小学',
  `junior_high_school` varchar(45) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '初中',
  `high_school` varchar(45) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '高中/职中',
  `colleges` varchar(45) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin DEFAULT NULL COMMENT '大专院校',
  PRIMARY KEY (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Records of profile（测试账号：GDEI小助手 gdeiassistant）
-- ----------------------------
BEGIN;
INSERT INTO `profile` (`username`, `nickname`, `birthday`, `degree`, `faculty`, `profession`, `major`, `location_region`, `location_state`, `location_city`, `hometown_region`, `hometown_state`, `hometown_city`, `enrollment`, `primary_school`, `junior_high_school`, `high_school`, `colleges`) VALUES
('gdeiassistant', 'GDEI小助手', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL);
COMMIT;

-- ----------------------------
-- Table structure for secret_comment
-- ----------------------------
DROP TABLE IF EXISTS `secret_comment`;
CREATE TABLE `secret_comment` (
  `id` int NOT NULL AUTO_INCREMENT COMMENT '校园树洞评论编号ID',
  `content_id` int unsigned NOT NULL COMMENT '校园树洞信息编号ID',
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '用户名',
  `comment` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '校园树洞评论内容',
  `avatar_theme` tinyint NOT NULL COMMENT '随机头像编号',
  `publish_time` datetime NOT NULL COMMENT '回复时间',
  KEY `idx_secret_comment_parent` (`content_id`,`id`),
  CONSTRAINT `fk_secret_comment_parent` FOREIGN KEY (`content_id`) REFERENCES `secret_content` (`id`) ON DELETE CASCADE,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Records of secret_comment
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for secret_content
-- ----------------------------
DROP TABLE IF EXISTS `secret_content`;
CREATE TABLE `secret_content` (
  `id` int unsigned NOT NULL AUTO_INCREMENT COMMENT '校园树洞信息编号ID',
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '用户名',
  `content` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '校园树洞信息内容',
  `theme` tinyint(1) NOT NULL COMMENT '校园树洞信息主题',
  `type` tinyint(1) NOT NULL COMMENT '校园树洞信息类型，0为文字树洞信息，1为语音树洞信息',
  `timer` tinyint(1) NOT NULL COMMENT '校园树洞信息是否在24小时后删除，0为否，1为是',
  `state` tinyint(1) NOT NULL COMMENT '校园树洞信息状态',
  `publish_time` datetime NOT NULL COMMENT '校园树洞信息发布时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=226 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Records of secret_content
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for secret_like
-- ----------------------------
DROP TABLE IF EXISTS `secret_like`;
CREATE TABLE `secret_like` (
  `id` int NOT NULL AUTO_INCREMENT COMMENT '校园树洞点赞编号ID',
  `content_id` int unsigned NOT NULL COMMENT '校园树洞信息编号ID',
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '用户名',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '点赞时间',
  CONSTRAINT `fk_secret_like_parent` FOREIGN KEY (`content_id`) REFERENCES `secret_content` (`id`) ON DELETE CASCADE,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_secret_like_content_user` (`content_id`,`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Records of secret_like
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for topic
-- ----------------------------
DROP TABLE IF EXISTS `topic`;
CREATE TABLE `topic` (
  `id` int NOT NULL AUTO_INCREMENT COMMENT '话题信息主键ID',
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '话题信息发布者用户名',
  `topic` varchar(15) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '话题信息关键词',
  `content` varchar(250) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '话题信息内容',
  `count` tinyint(1) NOT NULL COMMENT '话题信息图片数量',
  `publish_time` datetime NOT NULL COMMENT '话题信息发布时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Records of topic
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for topic_like
-- ----------------------------
DROP TABLE IF EXISTS `topic_like`;
CREATE TABLE `topic_like` (
  `id` int NOT NULL AUTO_INCREMENT COMMENT '话题信息点赞ID',
  `topic_id` int NOT NULL COMMENT '话题信息ID',
  `username` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '点赞者用户名',
  `create_time` datetime NOT NULL COMMENT '点赞时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_topic_like_topic_user` (`topic_id`,`username`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

-- ----------------------------
-- Records of topic_like
-- ----------------------------
BEGIN;
COMMIT;

-- ----------------------------
-- Table structure for app_user（应用账号权威模型）
-- ----------------------------
DROP TABLE IF EXISTS `campus_credential`;
DROP TABLE IF EXISTS `chat_message`;
DROP TABLE IF EXISTS `conversation_member`;
DROP TABLE IF EXISTS `conversation`;
DROP TABLE IF EXISTS `user_block`;
DROP TABLE IF EXISTS `user_follow`;
DROP TABLE IF EXISTS `app_user`;
DROP TABLE IF EXISTS `user`;
CREATE TABLE IF NOT EXISTS stored_asset (
  bucket varchar(128) NOT NULL, object_key varchar(256) NOT NULL,
  owner_id varchar(64) DEFAULT NULL, status varchar(16) NOT NULL,
  content_type varchar(100) DEFAULT NULL, byte_length bigint NOT NULL DEFAULT 0,
  updated_at datetime NOT NULL, PRIMARY KEY(bucket,object_key),
  KEY idx_stored_asset_cleanup(status,updated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

CREATE TABLE `app_user` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '应用账号内部主键',
  `public_id` char(36) NOT NULL COMMENT '公开 UUID',
  `status` varchar(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/CLOSED',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_app_user_public_id` (`public_id`),
  KEY `idx_app_user_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='应用账号';

CREATE TABLE `campus_credential` (
  `user_id` bigint NOT NULL COMMENT '应用账号ID',
  `campus_username` varchar(24) NOT NULL COMMENT '校园网络账号',
  `password` varchar(128) DEFAULT NULL COMMENT '密码（AES加密存储）',
  PRIMARY KEY (`user_id`),
  UNIQUE KEY `uk_campus_credential_username` (`campus_username`),
  CONSTRAINT `fk_campus_credential_user` FOREIGN KEY (`user_id`) REFERENCES `app_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='校园凭证';

DROP TABLE IF EXISTS `user_role`;
CREATE TABLE `user_role` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `username` varchar(24) NOT NULL COMMENT '校园账号用户名',
  `role_code` varchar(32) NOT NULL COMMENT '角色编码：SUPER_ADMIN/ADMIN/MODERATOR/OPERATOR',
  `granted_by` varchar(24) DEFAULT NULL COMMENT '授权人用户名',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '授权时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_role` (`username`, `role_code`),
  KEY `idx_user_role_code` (`role_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='管理员角色授权表';

BEGIN;
INSERT INTO `app_user` (`id`, `public_id`, `status`, `created_at`, `updated_at`) VALUES
(1, '11111111-1111-4111-8111-111111111111', 'ACTIVE', NOW(), NOW()),
(2, '22222222-2222-4222-8222-222222222222', 'ACTIVE', NOW(), NOW());
INSERT INTO `campus_credential` (`user_id`, `campus_username`, `password`) VALUES
(1, 'gdeiassistant', NULL),
(2, 'demo_peer', NULL);
-- 密码存 NULL：AES TypeHandler 不能可靠读取明文演示值。校园登录仍走现有真实认证入口，不假冒 demo 成功。
COMMIT;

CREATE TABLE `user_follow` (
  `follower_id` bigint NOT NULL,
  `followee_id` bigint NOT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`follower_id`,`followee_id`),
  KEY `idx_user_follow_followee` (`followee_id`,`created_at`,`follower_id`),
  KEY `idx_user_follow_follower` (`follower_id`,`created_at`,`followee_id`),
  CONSTRAINT `fk_user_follow_follower` FOREIGN KEY (`follower_id`) REFERENCES `app_user` (`id`),
  CONSTRAINT `fk_user_follow_followee` FOREIGN KEY (`followee_id`) REFERENCES `app_user` (`id`),
  CONSTRAINT `chk_user_follow_not_self` CHECK (`follower_id` <> `followee_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

CREATE TABLE `user_block` (
  `blocker_id` bigint NOT NULL,
  `blocked_id` bigint NOT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`blocker_id`,`blocked_id`),
  KEY `idx_user_block_blocked` (`blocked_id`,`created_at`,`blocker_id`),
  CONSTRAINT `fk_user_block_blocker` FOREIGN KEY (`blocker_id`) REFERENCES `app_user` (`id`),
  CONSTRAINT `fk_user_block_blocked` FOREIGN KEY (`blocked_id`) REFERENCES `app_user` (`id`),
  CONSTRAINT `chk_user_block_not_self` CHECK (`blocker_id` <> `blocked_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

CREATE TABLE `conversation` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_low_id` bigint NOT NULL,
  `user_high_id` bigint NOT NULL,
  `last_seq` bigint NOT NULL DEFAULT 0,
  `last_message_at` datetime DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_conversation_pair` (`user_low_id`,`user_high_id`),
  KEY `idx_conversation_updated` (`last_message_at`,`id`),
  CONSTRAINT `fk_conversation_low` FOREIGN KEY (`user_low_id`) REFERENCES `app_user` (`id`),
  CONSTRAINT `fk_conversation_high` FOREIGN KEY (`user_high_id`) REFERENCES `app_user` (`id`),
  CONSTRAINT `chk_conversation_ordered` CHECK (`user_low_id` < `user_high_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

CREATE TABLE `conversation_member` (
  `conversation_id` bigint NOT NULL,
  `user_id` bigint NOT NULL,
  `last_read_seq` bigint NOT NULL DEFAULT 0,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`conversation_id`,`user_id`),
  KEY `idx_conversation_member_user` (`user_id`,`conversation_id`),
  CONSTRAINT `fk_conversation_member_conv` FOREIGN KEY (`conversation_id`) REFERENCES `conversation` (`id`),
  CONSTRAINT `fk_conversation_member_user` FOREIGN KEY (`user_id`) REFERENCES `app_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

CREATE TABLE `chat_message` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `conversation_id` bigint NOT NULL,
  `seq` bigint NOT NULL,
  `sender_id` bigint NOT NULL,
  `client_message_id` char(36) NOT NULL,
  `type` varchar(16) NOT NULL DEFAULT 'TEXT',
  `content` varchar(4000) NOT NULL,
  `image_key` varchar(255) DEFAULT NULL,
  `image_content_type` varchar(64) DEFAULT NULL,
  `image_width` int DEFAULT NULL,
  `image_height` int DEFAULT NULL,
  `image_size` int DEFAULT NULL,
  `image_sha256` char(64) DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_chat_message_seq` (`conversation_id`,`seq`),
  UNIQUE KEY `uk_chat_message_client` (`conversation_id`,`sender_id`,`client_message_id`),
  KEY `idx_chat_message_created` (`conversation_id`,`created_at`,`id`),
  CONSTRAINT `fk_chat_message_conv` FOREIGN KEY (`conversation_id`) REFERENCES `conversation` (`id`),
  CONSTRAINT `fk_chat_message_sender` FOREIGN KEY (`sender_id`) REFERENCES `app_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

BEGIN;
INSERT INTO `profile` (`username`, `nickname`) VALUES ('demo_peer', '演示同学')
ON DUPLICATE KEY UPDATE `nickname`=VALUES(`nickname`);
INSERT INTO `privacy` (`username`, `is_location_open`, `is_hometown_open`, `is_introduction_open`, `is_faculty_open`, `is_major_open`, `is_enrollment_open`, `is_age_open`, `is_cache_allow`, `is_quick_auth_allow`, `is_robots_index_allow`, `dm_policy`) VALUES
('demo_peer', 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 'MUTUAL')
ON DUPLICATE KEY UPDATE `dm_policy`=VALUES(`dm_policy`);
COMMIT;

-- ----------------------------
-- Table structure for feedback
-- ----------------------------
DROP TABLE IF EXISTS `feedback`;
CREATE TABLE `feedback` (
  `id` int NOT NULL AUTO_INCREMENT COMMENT '反馈ID',
  `username` varchar(24) NOT NULL COMMENT '提交人用户名',
  `content` varchar(500) NOT NULL COMMENT '反馈内容',
  `contact` varchar(100) DEFAULT NULL COMMENT '联系方式（选填）',
  `type` varchar(50) DEFAULT NULL COMMENT '反馈类型',
  `status` varchar(24) NOT NULL DEFAULT 'PENDING' COMMENT '工单状态：PENDING/IN_PROGRESS/RESOLVED/CLOSED',
  `handler_username` varchar(24) DEFAULT NULL COMMENT '处理人用户名',
  `reply_content` varchar(500) DEFAULT NULL COMMENT '处理回复内容',
  `replied_at` datetime DEFAULT NULL COMMENT '回复时间',
  `create_time` datetime NOT NULL COMMENT '提交时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_feedback_status_time` (`status`, `create_time`),
  KEY `idx_feedback_username` (`username`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='用户帮助与反馈';

DROP TABLE IF EXISTS `content_report`;
CREATE TABLE `content_report` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '举报ID',
  `module` varchar(32) NOT NULL COMMENT '所属社区模块：secret/express/marketplace/lostandfound/topic/photograph/delivery/dating',
  `target_id` varchar(64) NOT NULL COMMENT '被举报对象ID',
  `reporter_username` varchar(24) NOT NULL COMMENT '举报人用户名',
  `reason` varchar(64) NOT NULL COMMENT '举报原因分类',
  `detail` varchar(300) DEFAULT NULL COMMENT '补充说明',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '处理状态：0待处理/1已处置/2已驳回',
  `handler_username` varchar(24) DEFAULT NULL COMMENT '处理人用户名',
  `action_taken` varchar(128) DEFAULT NULL COMMENT '处置结果说明',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '举报时间',
  `handled_at` datetime DEFAULT NULL COMMENT '处理时间',
  PRIMARY KEY (`id`),
  KEY `idx_report_status_created` (`status`, `created_at`),
  KEY `idx_report_target` (`module`, `target_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='社区内容举报表';

DROP TABLE IF EXISTS `user_sanction`;
CREATE TABLE `user_sanction` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '处罚ID',
  `username` varchar(24) NOT NULL COMMENT '被处罚用户名',
  `sanction_type` varchar(16) NOT NULL COMMENT '处罚类型：MUTE/BAN',
  `reason` varchar(255) NOT NULL COMMENT '处罚原因',
  `operator_username` varchar(24) NOT NULL COMMENT '操作管理员',
  `expires_at` datetime DEFAULT NULL COMMENT '到期时间，NULL表示永久',
  `active` tinyint(1) NOT NULL DEFAULT 1 COMMENT '是否生效中',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `lifted_at` datetime DEFAULT NULL COMMENT '解除时间',
  PRIMARY KEY (`id`),
  KEY `idx_user_sanction_user_active` (`username`, `active`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='用户违规处罚记录';

-- ----------------------------
-- Records of feedback
-- ----------------------------
BEGIN;
COMMIT;

-- =============================================================================
-- 开箱即用 Mock 数据（关联用户均为 gdeiassistant）
-- 图片说明：失物招领、二手、校园拍拍、话题的图片均存 R2，无独立 xxx_picture 子表。
-- 路径规则：lostandfound/{id}_{index}.jpg、ershou/{id}_{index}.jpg、
--          photograph/{id}_{index}.jpg、topic/{id}_{index}.jpg。
-- 前端若无 R2 可对无图项使用占位 https://picsum.photos/400/300
-- =============================================================================

-- 失物招领 lostandfound（item_type 0手机 1校园卡 2身份证 3银行卡 4书 5钥匙 6包包 7衣帽 8校园代步 9运动健身 10数码配件 11其他；lost_type 0寻主 1寻物；state 0寻主/寻物中 1确认寻回）
INSERT INTO `lostandfound` (`username`,`name`,`description`,`location`,`item_type`,`lost_type`,`qq`,`wechat`,`phone`,`state`,`publish_time`) VALUES
('gdeiassistant','黑色华为手机','华为Mate40 黑色 于图书馆三楼阅览室遗失，有蓝色手机壳','图书馆三楼阅览室',0,1,'123456789','wxid_abc','13800138000',0,NOW() - INTERVAL 2 DAY),
('gdeiassistant','校园一卡通','姓名李某某 学号2021开头 在食堂打饭时遗失','第一食堂窗口',1,0,'987654321',NULL,NULL,0,NOW() - INTERVAL 1 DAY),
('gdeiassistant','一串钥匙','共三把钥匙 含一个小熊钥匙扣 在田径场捡到','田径场看台',5,0,NULL,'wxid_xyz','13900139000',1,NOW() - INTERVAL 5 DAY),
('gdeiassistant','蓝色雨伞','折叠伞 伞柄有磨损 在综合楼B栋捡到','综合楼B栋二楼',7,0,'111222333',NULL,NULL,0,NOW() - INTERVAL 3 DAY),
('gdeiassistant','身份证','姓名张某某 在体育馆捡到','体育馆更衣室',2,0,NULL,NULL,'13700137000',0,NOW() - INTERVAL 4 DAY),
('gdeiassistant','英语四级准考证','2024年6月考场 姓名王某某 在自习室遗失','教学楼A栋302',11,1,'222333444',NULL,'13600136000',0,NOW() - INTERVAL 6 DAY),
('gdeiassistant','黑色双肩包','内有高数课本和笔记本 在食堂占座时被拿错','第二食堂',6,1,NULL,'wxid_back','13500135000',0,NOW() - INTERVAL 7 DAY),
('gdeiassistant','蓝牙耳机','白色 AirPods 收纳盒 在操场跑步后遗失','田径场跑道',10,1,'333444555',NULL,NULL,1,NOW() - INTERVAL 10 DAY),
('gdeiassistant','学生证','照片栏有钢印 在图书馆闸机处捡到','图书馆一楼闸机',11,0,NULL,NULL,'13400134000',0,NOW() - INTERVAL 1 DAY),
('gdeiassistant','钱包','棕色皮质 内有校园卡和少量现金 在体育馆更衣室','体育馆更衣室',3,0,'444555666','wxid_wallet',NULL,0,NOW() - INTERVAL 8 DAY);

-- 树洞 secret_content（theme 主题；type 0文本 1语音；timer 0否 1是24h删除；state 0已发布）
INSERT INTO `secret_content` (`username`,`content`,`theme`,`type`,`timer`,`state`,`publish_time`) VALUES
('gdeiassistant','今天高数考完了，感觉还行，希望别挂科～',1,0,0,0,NOW() - INTERVAL 1 DAY),
('gdeiassistant','图书馆占座现象能不能少一点，早上七点去都没位置了',2,0,0,0,NOW() - INTERVAL 2 DAY),
('gdeiassistant','有没有一起备考教资的同学，可以一起刷题互相监督',3,0,0,0,NOW() - INTERVAL 3 DAY),
('gdeiassistant','食堂新开的窗口味道不错，安利给各位',1,0,0,0,NOW() - INTERVAL 4 DAY),
('gdeiassistant','明天体测加油，大家早点休息',2,0,0,0,NOW() - INTERVAL 5 DAY);

-- 二手 ershou（type 0校园代步 1手机 2电脑 3数码配件 4数码 5电器 6运动健身 7衣物伞帽 8图书教材 9租赁 10生活娱乐 11其他；state 0下架 1待出售 2已出售）
INSERT INTO `ershou` (`username`,`name`,`description`,`price`,`location`,`type`,`qq`,`phone`,`state`,`publish_time`) VALUES
('gdeiassistant','九成新电动车','小牛U1 白色 续航约40km 带发票',1200,'海珠校区',0,'123456789','13800138000',1,NOW() - INTERVAL 2 DAY),
('gdeiassistant','高等数学第七版上下册','同济版 有少量笔记 无缺页',25,'花都校区',8,'987654321',NULL,1,NOW() - INTERVAL 1 DAY),
('gdeiassistant','机械键盘','雷柏V500 青轴 使用半年',80,'海珠校区',4,'111222333','13900139000',2,NOW() - INTERVAL 5 DAY),
('gdeiassistant','小功率电煮锅','宿舍可用 1.5L 九成新',35,'花都校区',5,NULL,NULL,1,NOW() - INTERVAL 3 DAY),
('gdeiassistant','自行车','凤凰牌 带锁 毕业出',150,'海珠校区',0,NULL,'13800138000',1,NOW() - INTERVAL 4 DAY),
('gdeiassistant','大学物理教材','张三慧版 两册 无勾画',30,'海珠校区',8,'555666777',NULL,1,NOW() - INTERVAL 6 DAY),
('gdeiassistant','瑜伽垫','加厚防滑 使用一学期',20,'花都校区',6,NULL,'13700137000',1,NOW() - INTERVAL 7 DAY),
('gdeiassistant','台灯','护眼LED 可调光 宿舍用',45,'海珠校区',5,'666777888','13600136000',1,NOW() - INTERVAL 8 DAY),
('gdeiassistant','有线耳机','入耳式 音质良好 闲置',15,'花都校区',4,NULL,NULL,2,NOW() - INTERVAL 9 DAY),
('gdeiassistant','冬季棉被','1.5米 厚实 毕业带不走',50,'海珠校区',7,'777888999','13500135000',1,NOW() - INTERVAL 10 DAY),
('gdeiassistant','线性代数辅导书','配套习题详解 几乎全新',18,'花都校区',8,NULL,'13400134000',1,NOW() - INTERVAL 11 DAY);

-- 表白墙 express（self_gender/person_gender 0男 1女 2其他或保密）
INSERT INTO `express` (`username`,`nickname`,`realname`,`self_gender`,`name`,`content`,`person_gender`,`publish_time`) VALUES
('gdeiassistant','小助手','',0,'某同学','在图书馆经常看到你在窗边看书，想认识一下，又怕打扰。如果能看到这条，可以回复我吗？',1,NOW() - INTERVAL 1 DAY),
('gdeiassistant','匿名','',1,'那个穿白衬衫的男生','周三下午在球场打球的你，笑容很好看。',0,NOW() - INTERVAL 2 DAY),
('gdeiassistant','路人甲',NULL,0,'全体考研人','祝大家一战成硕，加油！',2,NOW() - INTERVAL 3 DAY);

-- 校园拍拍 photograph（type 0生活照 1校园照 2毕业照；count 为图片张数，图片存 R2 photograph/{id}_{index}.jpg）
INSERT INTO `photograph` (`title`,`count`,`content`,`type`,`username`,`create_time`) VALUES
('校园秋色',2,'图书馆前的银杏黄了',1,'gdeiassistant',NOW() - INTERVAL 2 DAY),
('宿舍日常',1,'周末小聚',0,'gdeiassistant',NOW() - INTERVAL 1 DAY);

-- 话题 topic（count 为图片数量，图片存 R2 topic/{id}_{index}.jpg）
INSERT INTO `topic` (`username`,`topic`,`content`,`count`,`publish_time`) VALUES
('gdeiassistant','考研','今年考研的同学们加油，坚持到底就是胜利！',1,NOW() - INTERVAL 1 DAY),
('gdeiassistant','食堂','二饭新窗口麻辣烫不错',0,NOW() - INTERVAL 2 DAY);

-- =============================================================================
-- gdeiassistant_data 库（业务库 data：公告 / 电费 / 黄页 / 阅读）
-- 黄页功能跨库查询时请使用 gdeiassistant_data.yellow_page、gdeiassistant_data.yellow_page_type
-- =============================================================================
CREATE TABLE IF NOT EXISTS account_deletion_cleanup (
  id varchar(36) NOT NULL,
  username varchar(24) DEFAULT NULL,
  resetname varchar(24) NOT NULL,
  user_id bigint DEFAULT NULL,
  status varchar(16) NOT NULL,
  attempts int NOT NULL DEFAULT 0,
  next_attempt_at datetime NOT NULL,
  locked_until datetime DEFAULT NULL,
  error_code varchar(100) DEFAULT NULL,
  PRIMARY KEY(id),
  UNIQUE KEY uk_cleanup_resetname(resetname),
  KEY idx_cleanup_retry(status,next_attempt_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

USE gdeiassistant_data;

DROP TABLE IF EXISTS `announcement`;
CREATE TABLE `announcement` (
  `id` int NOT NULL AUTO_INCREMENT COMMENT '通知公告ID',
  `title` varchar(50) NOT NULL COMMENT '通知公告标题',
  `content` varchar(250) NOT NULL COMMENT '通知公告内容',
  `publish_time` datetime NOT NULL COMMENT '通知公告发布时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Apply to the configured data database before deploying the new announcement unread endpoints.
CREATE TABLE IF NOT EXISTS announcement_read (
  username VARCHAR(24) COLLATE utf8mb4_bin NOT NULL,
  announcement_id INT NOT NULL,
  PRIMARY KEY (username, announcement_id),
  CONSTRAINT fk_announcement_read FOREIGN KEY (announcement_id) REFERENCES announcement(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

DROP TABLE IF EXISTS `electricfees`;
CREATE TABLE `electricfees` (
  `id` int NOT NULL AUTO_INCREMENT COMMENT '电费记录主键ID',
  `year` smallint NOT NULL COMMENT '年份',
  `building_number` varchar(5) NOT NULL COMMENT '大楼号',
  `room_number` smallint NOT NULL COMMENT '宿舍号',
  `people_number` tinyint(1) NOT NULL COMMENT '入住人数',
  `department` varchar(10) NOT NULL COMMENT '院系',
  `number` bigint NOT NULL COMMENT '学号',
  `name` varchar(10) NOT NULL COMMENT '姓名',
  `used_electric_amount` float NOT NULL COMMENT '用电数额',
  `free_electric_amount` float NOT NULL COMMENT '免费电额',
  `fee_based_electric_amount` float NOT NULL COMMENT '计费电数',
  `electric_price` decimal(10,4) NOT NULL COMMENT '电价',
  `total_electric_bill` decimal(12,2) NOT NULL COMMENT '总电费',
  `average_electric_bill` decimal(12,2) NOT NULL COMMENT '平均电费',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin ROW_FORMAT=DYNAMIC;

DROP TABLE IF EXISTS `reading`;
CREATE TABLE `reading` (
  `id` varchar(43) NOT NULL COMMENT '专题阅读信息主键ID',
  `title` varchar(50) NOT NULL COMMENT '专题阅读信息标题',
  `description` varchar(150) NOT NULL COMMENT '专题阅读信息描述',
  `link` varchar(250) NOT NULL COMMENT '专题阅读信息链接',
  `create_time` datetime NOT NULL COMMENT '专题阅读信息创建时间',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

DROP TABLE IF EXISTS `yellow_page`;
CREATE TABLE `yellow_page` (
  `id` int NOT NULL AUTO_INCREMENT COMMENT '黄页信息主键ID',
  `type_code` int NOT NULL COMMENT '类别',
  `section` varchar(25) NOT NULL COMMENT '单位',
  `campus` varchar(5) DEFAULT NULL COMMENT '校区',
  `major_phone` varchar(15) DEFAULT NULL COMMENT '主要电话',
  `minor_phone` varchar(15) DEFAULT NULL COMMENT '次要电话',
  `address` varchar(45) DEFAULT NULL COMMENT '地址',
  `email` varchar(35) DEFAULT NULL COMMENT '电子邮箱',
  `website` varchar(85) DEFAULT NULL COMMENT '网站',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='校园黄页信息';

DROP TABLE IF EXISTS `yellow_page_type`;
CREATE TABLE `yellow_page_type` (
  `type_code` int NOT NULL AUTO_INCREMENT,
  `type_name` varchar(15) NOT NULL,
  PRIMARY KEY (`type_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

INSERT INTO `yellow_page_type` (`type_code`, `type_name`) VALUES (1, '倾听与倾诉'),(2, '故障保修'),(3, '网络'),(4, '党务'),(5, '医疗与救援'),(6, '生活与保障'),(7, '职能部门'),(8, '就业创业'),(9, '院系部门'),(10, '举报和申诉'),(11, '紧急求助');
INSERT INTO `yellow_page` (`id`, `type_code`, `section`, `campus`, `major_phone`, `minor_phone`, `address`, `email`, `website`) VALUES
(409, 11, '消防报警', '国家', '119', NULL, NULL, NULL, NULL),(410, 11, '医疗急救', '国家', '120', NULL, NULL, NULL, NULL),(411, 11, '交通事故报警', '国家', '122', NULL, NULL, NULL, NULL),(412, 11, '短信报警', '国家', '12110', NULL, NULL, NULL, NULL),(413, 10, '国家邮政局申诉', '国家', NULL, NULL, NULL, NULL, 'http://sswz.spb.gov.cn/'),(414, 10, '司法服务热线', '司法', '12368', NULL, NULL, NULL, NULL),(415, 10, '司法援助热线', '司法', '12348', NULL, NULL, NULL, 'http://www.12348.gov.cn/'),(416, 10, '国家工业和信息化部电信用户申诉', '国家', '12300', NULL, '北京市西城区月坛南街11号电信用户申诉受理中心', 'accept@chinatcc.gov.cn', 'http://www.chinatcc.gov.cn:8080/cms/shensus/'),(417, 10, '国家教育部统一监督举报', '国家', '010-66092315', NULL, NULL, '12391@moe.edu.cn', 'http://www.moe.gov.cn/jyb_hygq/hygq_tsjb/201505/t20150520_184529.html'),(418, 10, '国家信访局投诉和建议', '国家', '010—68015310', NULL, '北京市西城区月坛南街8号', NULL, 'http://wsxf.gjxfj.gov.cn/zfp/webroot/index.html'),(419, 10, '国家工商总局消费者维权申诉', '国家', '12315', NULL, NULL, NULL, 'http://www.315.gov.cn'),(420, 10, '广州市人民政府服务', '市政', '12345', NULL, NULL, NULL, 'http://gz12345.gz.gov.cn/'),
(421, 1, '心理健康教育与辅导中心（海珠校区）', '海珠', '34114108', NULL, '田家炳大楼2楼', NULL, NULL),(422, 1, '心理健康教育与辅导中心（花都校区）', '花都', '36967712', NULL, '花都校区实验楼205', NULL, NULL),(423, 1, '心灵之约（海珠校区）', '海珠', '34113456', NULL, '学生宿舍4栋1楼，党员工作站内', NULL, NULL),(424, 1, '心灵之约（花都校区）', '花都', '34113987', NULL, '学生宿舍4栋1楼，党员工作站内', NULL, NULL),(425, 2, '宿舍管理科', '海珠', '34113723', NULL, '学生宿舍4栋007、008', NULL, NULL),(426, 2, '物业服务中心', '花都', '18011902709', NULL, '学生宿舍1栋1楼', NULL, NULL),(427, 3, '网络中心（海珠校区）', '海珠', '34113702', NULL, '综合楼B2203', NULL, 'http://web.gdei.edu.cn/nic/'),(428, 3, '网络中心（花都校区）', '花都', '36967722', NULL, '图书馆220', NULL, NULL),(429, 4, '党代表工作室（海珠校区）', '海珠', '34113023', NULL, '综合楼18楼1806', NULL, NULL),(430, 4, '党代表工作室（花都校区）', '花都', '36967719', NULL, '图书馆708', NULL, NULL),(431, 4, '党政办公室', '海珠', '34113736', NULL, '综合楼15楼', NULL, 'http://web.gdei.edu.cn/xyb/'),
(432, 5, '监控中心（紧急事务报告）', '花都', '36967733', NULL, NULL, NULL, NULL),(433, 5, '物业安保24小时值班', '花都', '36967733', NULL, NULL, NULL, NULL),(434, 5, '电梯应急救援（海珠校区）', '海珠', '96333', NULL, NULL, NULL, NULL),(435, 5, '电梯应急救援', '花都', '18837490602', '18837490597', NULL, NULL, NULL),(436, 5, '医务室（海珠校区）', '海珠', '34113271', NULL, '学生宿舍', NULL, NULL),(437, 5, '医务室（花都校区）', '花都', '36967710', NULL, '学生宿舍2栋1楼', NULL, NULL),(438, 5, '医保办', '海珠', '34113511', NULL, NULL, NULL, NULL),(439, 6, '水电中心值班处', '海珠', '34113363', NULL, NULL, NULL, NULL),(440, 6, '卡务中心', '花都', '36967715', NULL, '学生宿舍1栋1楼', NULL, NULL),(441, 6, '5栋宿舍楼送水', '海珠', '15920841618', NULL, '学生宿舍5栋', NULL, NULL),(442, 6, '培训楼招待处', '海珠', '34113500', NULL, '培训楼', NULL, NULL),(443, 6, '体育中心', '海珠', '34113643', '34113232', '体育中心', NULL, NULL),
(444, 7, '后勤基建处（海珠校区）', '海珠', '34113274', NULL, '综合楼9楼', NULL, 'http://web.gdei.edu.cn/hqc/'),(445, 7, '后勤基建处（花都校区）', '花都', '36967702', NULL, '图书馆705', NULL, 'http://web.gdei.edu.cn/hqc/'),(446, 7, '饭堂负责人（海珠校区）', '海珠', '13380052368', NULL, NULL, NULL, NULL),(447, 7, '饭堂负责人（花都校区第一饭堂）', '花都', '13533936083', NULL, NULL, NULL, NULL),(448, 7, '饭堂负责人（花都校区第二饭堂）', '花都', '15697632188', NULL, NULL, NULL, NULL),(449, 7, '饭堂负责人（花都校区第三饭堂）', '花都', '13725408927', NULL, NULL, NULL, NULL),(450, 7, '图书馆（海珠校区）', '海珠', '34113372', NULL, '图书馆大楼', NULL, 'http://lib.gdei.edu.cn/'),(451, 7, '图书馆（花都校区）', '花都', '39697731', NULL, '图书馆3楼大厅', NULL, 'http://lib.gdei.edu.cn/'),(452, 7, '教务处（海珠校区）', '海珠', '34113407', '34113249', '综合楼13楼', 'jwc@gdei.edu.cn', 'http://web.gdei.edu.cn/jwc/'),(453, 7, '教务处（花都校区）', '花都', '36967708', NULL, '图书馆703', NULL, 'http://web.gdei.edu.cn/jwc/'),(454, 7, '财务处（海珠校区）', '海珠', '34113275', NULL, '综合楼14楼', NULL, 'http://web.gdei.edu.cn/cwc/'),(455, 7, '财务处（花都校区）', '花都', '36967721', NULL, '学生宿舍3栋1楼', NULL, 'http://web.gdei.edu.cn/cwc/'),(456, 7, '学生工作部（处）（海珠校区）', '海珠', '34113360', NULL, '综合楼12楼', NULL, 'http://web.gdei.edu.cn/xsc/'),(457, 7, '学生工作部（处）（花都校区）', '花都', '36967703', NULL, '图书馆702', NULL, 'http://web.gdei.edu.cn/xsc/'),(458, 7, '团委（海珠校区）', '海珠', '34113325', NULL, '综合楼12楼', NULL, 'http://web.gdei.edu.cn/tw/'),(459, 7, '团委（花都校区）', '花都', '36967703', NULL, '图书馆702', NULL, 'http://web.gdei.edu.cn/tw/'),
(460, 8, '招生办公室', '海珠', '34113327', NULL, '综合楼12楼', NULL, 'http://web.gdei.edu.cn/zsb/'),(461, 8, '纪检监察处', '海珠', '34113624', NULL, '综合楼18楼', 'jj@gdei.edu.cn', 'http://web.gdei.edu.cn/jwb/'),(462, 8, '就业指导中心', '海珠', '34114466', NULL, '综合楼12楼', NULL, 'http://210.38.64.162:9000/job'),(463, 9, '就业创业咨询预约（海珠校区）', '海珠', '34113716', NULL, '综合楼12楼1211室', 'jyzd@gdei.edu.cn', NULL),(464, 9, '就业创业咨询预约（花都校区）', '花都', '36967716', NULL, '图书馆2楼216室', 'jyzd@gdei.edu.cn', NULL),(465, 9, '教育学院', '海珠', '34113297', NULL, NULL, NULL, 'http://web.gdei.edu.cn/jyx/'),(466, 9, '物理与信息工程系', '海珠', '34113256', NULL, NULL, NULL, 'http://web.gdei.edu.cn/wlx/'),(467, 9, '生物与食品工程学院', '海珠', '34113257', NULL, NULL, NULL, 'http://web.gdei.edu.cn/swx/'),(468, 9, '体育学院', '海珠', '34113269', NULL, NULL, NULL, 'http://web.gdei.edu.cn/tyx/'),(469, 9, '中文系', '花都', '36967743', NULL, NULL, NULL, 'http://web.gdei.edu.cn/zwx/'),(470, 9, '政法系', '花都', '34113290', '34113397', NULL, NULL, 'http://web.gdei.edu.cn/zfx/'),(471, 9, '外语系', '花都', '36967750', '34113295', '实验楼509', NULL, 'http://web.gdei.edu.cn/wyx/'),(472, 9, '数学系', '花都', '34113296', '36967738', NULL, NULL, 'http://web.gdei.edu.cn/sxx/'),(473, 9, '化学系', '花都', '36967768', '34113456', NULL, NULL, 'http://web.gdei.edu.cn/hxx/'),(474, 9, '计算机科学系', '花都', '34115714', '36967761', NULL, NULL, 'http://web.gdei.edu.cn/jsjx/'),(475, 9, '音乐系', '花都', '36967776', '34114436', NULL, NULL, 'http://web.gdei.edu.cn/yyx/'),(476, 9, '美术学院', '花都', '36967771', '34113634', NULL, NULL, 'http://web.gdei.edu.cn/msx/');
INSERT INTO `announcement` (`title`, `content`, `publish_time`) VALUES
('校园助手系统上线通知', '广东二师助手已正式上线，欢迎同学们使用失物招领、二手交易、表白墙等功能。', NOW() - INTERVAL 7 DAY),
('图书馆开放时间调整', '即日起图书馆开放时间调整为 8:00—22:00，请同学们合理安排自习。', NOW() - INTERVAL 3 DAY),
('校园网缴费方式说明', '本学期校园网缴费请登录信息门户，支持微信、支付宝。欠费将影响选课与成绩查询。', NOW() - INTERVAL 10 DAY),
('体测补测安排', '体质健康测试补测时间为本周六上午 8:00—11:00，地点为田径场，请携带学生证。', NOW() - INTERVAL 4 DAY),
('宿舍热水供应时间', '海珠校区热水供应时间为 17:30—23:00，花都校区为 17:00—23:30，请同学们错峰使用。', NOW() - INTERVAL 6 DAY),
('四六级准考证打印', '请考生登录 CET 报名网站自行打印准考证，考试当日携带身份证、学生证、准考证。', NOW() - INTERVAL 8 DAY),
('教学楼空调开放通知', '即日起教学楼空调开放，请节约用电，离开时关闭空调与照明。', NOW() - INTERVAL 2 DAY),
('就业指导讲座预告', '本周三 14:30 综合楼 12 楼，就业指导中心举办简历与面试技巧讲座，欢迎参加。', NOW() - INTERVAL 1 DAY),
('校园卡补办流程', '校园卡遗失请先挂失，再持身份证到卡务中心补办，补办工本费 20 元。', NOW() - INTERVAL 5 DAY),
('寒假闭馆通知', '图书馆将于寒假期间闭馆，具体日期见官网。借阅到期日顺延至开馆后一周。', NOW() - INTERVAL 12 DAY);
INSERT INTO `reading` (`id`, `title`, `description`, `link`, `create_time`) VALUES
('sample-001', '开学季荐读：如何高效利用图书馆', '新学期图书馆资源使用指南与荐读书目。', 'https://lib.gdei.edu.cn/reading/guide', NOW() - INTERVAL 5 DAY),
('sample-002', '心理健康主题阅读', '情绪管理与压力应对专题文章合集。', 'https://lib.gdei.edu.cn/reading/mental', NOW() - INTERVAL 2 DAY),
('sample-003', '毕业论文写作规范', '本科毕业论文格式、引用与查重要求说明。', 'https://lib.gdei.edu.cn/reading/thesis', NOW() - INTERVAL 7 DAY),
('sample-004', '考研复试经验分享', '历年考研复试流程与常见问题汇总。', 'https://lib.gdei.edu.cn/reading/kaoyan', NOW() - INTERVAL 4 DAY),
('sample-005', '电子资源校外访问指南', 'VPN 与 CARSI 方式访问知网、万方等数据库。', 'https://lib.gdei.edu.cn/reading/remote', NOW() - INTERVAL 6 DAY),
('sample-006', '教资备考书目推荐', '教师资格证笔试、面试备考教材与真题推荐。', 'https://lib.gdei.edu.cn/reading/jiaozi', NOW() - INTERVAL 3 DAY),
('sample-007', '英语四六级备考专题', '听力、阅读、写作分项突破与真题解析。', 'https://lib.gdei.edu.cn/reading/cet', NOW() - INTERVAL 8 DAY),
('sample-008', '职业规划与就业指导', '简历撰写、面试技巧与实习渠道介绍。', 'https://lib.gdei.edu.cn/reading/career', NOW() - INTERVAL 1 DAY),
('sample-009', '校园安全与防诈提醒', '常见电信诈骗与校园贷防范知识。', 'https://lib.gdei.edu.cn/reading/safety', NOW() - INTERVAL 9 DAY),
('sample-010', '宿舍文明与卫生倡议', '文明宿舍评比标准与日常卫生注意事项。', 'https://lib.gdei.edu.cn/reading/dorm', NOW() - INTERVAL 10 DAY);

-- =============================================================================
-- gdeiassistant_log 库（充值 / 注销 / IP 日志）
-- =============================================================================
USE gdeiassistant_log;

DROP TABLE IF EXISTS `charge_log`;
CREATE TABLE `charge_log` (
  `id` int unsigned NOT NULL AUTO_INCREMENT COMMENT '校园卡充值记录编号ID',
  `username` varchar(24) NOT NULL COMMENT '用户名',
  `amount` int NOT NULL COMMENT '充值金额',
  `time` datetime NOT NULL COMMENT '充值时间',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin ROW_FORMAT=DYNAMIC;

DROP TABLE IF EXISTS `charge_order`;
CREATE TABLE `charge_order` (
  `order_id` varchar(36) NOT NULL COMMENT '服务端生成的充值订单ID',
  `username` varchar(24) NOT NULL COMMENT '用户名',
  `amount` int NOT NULL COMMENT '充值金额',
  `status` varchar(32) NOT NULL COMMENT '订单状态',
  `idempotency_key_hash` varchar(64) DEFAULT NULL COMMENT '幂等键哈希',
  `payload_fingerprint` varchar(64) DEFAULT NULL COMMENT '请求参数指纹',
  `request_id` varchar(64) DEFAULT NULL COMMENT '请求链路ID',
  `device_id_hash` varchar(64) DEFAULT NULL COMMENT '设备标识哈希',
  `external_order_no` varchar(128) DEFAULT NULL COMMENT '外部订单号',
  `external_trade_no` varchar(128) DEFAULT NULL COMMENT '外部交易号',
  `school_trade_no` varchar(128) DEFAULT NULL COMMENT '学校侧流水号',
  `payment_url_hash` varchar(64) DEFAULT NULL COMMENT '支付URL哈希',
  `error_code` varchar(64) DEFAULT NULL COMMENT '脱敏错误码',
  `error_message_sanitized` varchar(255) DEFAULT NULL COMMENT '脱敏错误摘要',
  `unknown_reason` varchar(255) DEFAULT NULL COMMENT 'UNKNOWN原因摘要',
  `created_at` datetime NOT NULL COMMENT '创建时间',
  `updated_at` datetime NOT NULL COMMENT '更新时间',
  `submitted_at` datetime DEFAULT NULL COMMENT '提交外部系统时间',
  `completed_at` datetime DEFAULT NULL COMMENT '完成当前阶段时间',
  `last_checked_at` datetime DEFAULT NULL COMMENT '最近补偿查询时间',
  `check_count` int NOT NULL DEFAULT 0 COMMENT '补偿查询次数',
  `manual_review_at` datetime DEFAULT NULL COMMENT '人工处理时间',
  `manual_review_note` varchar(255) DEFAULT NULL COMMENT '人工处理备注',
  `version` int NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
  PRIMARY KEY (`order_id`),
  KEY `idx_charge_order_username_created` (`username`, `created_at`),
  UNIQUE KEY `idx_charge_order_idempotency_hash` (`username`, `idempotency_key_hash`),
  KEY `idx_charge_order_status_updated` (`status`, `updated_at`),
  KEY `idx_charge_order_external_order_no` (`external_order_no`),
  KEY `idx_charge_order_user_key_fingerprint` (`username`, `idempotency_key_hash`, `payload_fingerprint`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin ROW_FORMAT=DYNAMIC COMMENT='充值订单状态记录';

DROP TABLE IF EXISTS `close_log`;
CREATE TABLE `close_log` (
  `id` int NOT NULL AUTO_INCREMENT COMMENT '注销账户记录编号ID',
  `username` varchar(24) NOT NULL COMMENT '用户原账户用户名',
  `resetname` varchar(24) NOT NULL COMMENT '用户注销后用户名',
  `time` datetime NOT NULL COMMENT '注销时间',
  UNIQUE KEY `uk_close_log_resetname` (`resetname`),
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin ROW_FORMAT=DYNAMIC;

DROP TABLE IF EXISTS `ip_log`;
CREATE TABLE `ip_log` (
  `id` int NOT NULL AUTO_INCREMENT COMMENT 'IP地址记录编号',
  `username` varchar(24) NOT NULL COMMENT '用户名',
  `type` tinyint(1) NOT NULL COMMENT 'IP地址记录类型',
  `ip` varchar(45) NOT NULL COMMENT 'IP地址',
  `network` varchar(15) NOT NULL COMMENT 'IP地址运营商类型',
  `country` varchar(15) DEFAULT NULL COMMENT 'IP地址所属国家',
  `province` varchar(15) DEFAULT NULL COMMENT 'IP地址所属省份',
  `city` varchar(15) DEFAULT NULL COMMENT 'IP所属城市',
  `time` datetime NOT NULL COMMENT 'IP地址记录时间',
  PRIMARY KEY (`id`),
  KEY `idx_ip_log_username_type_time` (`username`, `type`, `time` DESC) COMMENT '支持按用户名+类型分页查询'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;

DROP TABLE IF EXISTS `admin_audit_log`;
CREATE TABLE `admin_audit_log` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '审计日志ID',
  `operator_username` varchar(24) NOT NULL COMMENT '操作管理员用户名',
  `action` varchar(64) NOT NULL COMMENT '操作动作标识',
  `target_module` varchar(32) NOT NULL COMMENT '目标模块',
  `target_id` varchar(64) DEFAULT NULL COMMENT '目标对象ID',
  `reason` varchar(255) DEFAULT NULL COMMENT '操作原因或备注',
  `ip_address` varchar(64) DEFAULT NULL COMMENT '操作IP',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  PRIMARY KEY (`id`),
  KEY `idx_admin_audit_created` (`created_at` DESC),
  KEY `idx_admin_audit_operator` (`operator_username`, `created_at` DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='管理后台操作审计日志';

SET FOREIGN_KEY_CHECKS = 1;
