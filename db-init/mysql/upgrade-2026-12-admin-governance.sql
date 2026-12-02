-- =============================================================================
-- 增量升级脚本：管理后台 RBAC、内容举报、用户治理、反馈工单闭环与操作审计日志
-- 适用对象：MySQL 8.0 / 8.4 存量或新建 gdeiassistant 与 gdeiassistant_log 库
-- 注意：本脚本完全幂等且不删除存量表数据，可安全重复执行。
-- =============================================================================

USE `gdeiassistant`;

CREATE TABLE IF NOT EXISTS `user_role` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `username` varchar(24) NOT NULL COMMENT '校园账号用户名',
  `role_code` varchar(32) NOT NULL COMMENT '角色编码：SUPER_ADMIN/ADMIN/MODERATOR/OPERATOR',
  `granted_by` varchar(24) DEFAULT NULL COMMENT '授权人用户名',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '授权时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_role` (`username`, `role_code`),
  KEY `idx_user_role_code` (`role_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='管理员角色授权表';

CREATE TABLE IF NOT EXISTS `content_report` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '举报ID',
  `module` varchar(32) NOT NULL COMMENT '所属社区模块',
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

CREATE TABLE IF NOT EXISTS `user_sanction` (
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

DROP PROCEDURE IF EXISTS `upgrade_feedback_columns_202612`;
DELIMITER //
CREATE PROCEDURE `upgrade_feedback_columns_202612`()
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'feedback' AND COLUMN_NAME = 'status'
  ) THEN
    ALTER TABLE `feedback` ADD COLUMN `status` varchar(24) NOT NULL DEFAULT 'PENDING' COMMENT '工单状态：PENDING/IN_PROGRESS/RESOLVED/CLOSED' AFTER `type`;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'feedback' AND COLUMN_NAME = 'handler_username'
  ) THEN
    ALTER TABLE `feedback` ADD COLUMN `handler_username` varchar(24) DEFAULT NULL COMMENT '处理人用户名' AFTER `status`;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'feedback' AND COLUMN_NAME = 'reply_content'
  ) THEN
    ALTER TABLE `feedback` ADD COLUMN `reply_content` varchar(500) DEFAULT NULL COMMENT '处理回复内容' AFTER `handler_username`;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'feedback' AND COLUMN_NAME = 'replied_at'
  ) THEN
    ALTER TABLE `feedback` ADD COLUMN `replied_at` datetime DEFAULT NULL COMMENT '回复时间' AFTER `reply_content`;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'feedback' AND COLUMN_NAME = 'updated_at'
  ) THEN
    ALTER TABLE `feedback` ADD COLUMN `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间' AFTER `create_time`;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'feedback' AND INDEX_NAME = 'idx_feedback_status_time'
  ) THEN
    ALTER TABLE `feedback` ADD INDEX `idx_feedback_status_time` (`status`, `create_time`);
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'feedback' AND INDEX_NAME = 'idx_feedback_username'
  ) THEN
    ALTER TABLE `feedback` ADD INDEX `idx_feedback_username` (`username`, `create_time`);
  END IF;
END //
DELIMITER ;
CALL `upgrade_feedback_columns_202612`();
DROP PROCEDURE IF EXISTS `upgrade_feedback_columns_202612`;

USE `gdeiassistant_log`;

CREATE TABLE IF NOT EXISTS `admin_audit_log` (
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
