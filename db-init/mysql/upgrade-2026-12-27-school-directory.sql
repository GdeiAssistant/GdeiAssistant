-- Optional school directory. Safe to reapply to the application schema.
USE `gdeiassistant`;

CREATE TABLE IF NOT EXISTS `campus_school` (
  `school_id` varchar(8) NOT NULL,
  `auth` varchar(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `name` varchar(128) NOT NULL,
  `host` varchar(253) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `port` smallint unsigned DEFAULT NULL,
  `ssl` tinyint(1) NOT NULL DEFAULT 1,
  `path_prefix` varchar(128) DEFAULT NULL,
  `login_variant` varchar(16) DEFAULT NULL,
  `enabled` tinyint(1) NOT NULL DEFAULT 0,
  `generation` bigint NOT NULL DEFAULT 1,
  `created_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `effective_port` smallint unsigned AS (COALESCE(`port`, IF(`ssl`, 443, 80))) STORED,
  `prefix_key` varchar(128) CHARACTER SET ascii COLLATE ascii_bin AS (COALESCE(`path_prefix`, '')) STORED,
  PRIMARY KEY (`school_id`),
  UNIQUE KEY `uk_campus_installation` (`auth`, `host`, `effective_port`, `ssl`, `prefix_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='适配器学校目录';
