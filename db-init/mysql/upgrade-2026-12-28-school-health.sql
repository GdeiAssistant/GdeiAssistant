-- Apply after the school directory upgrade. Health timestamps use UTC.
USE `gdeiassistant`;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'campus_school' AND COLUMN_NAME = 'managed'),
  'SELECT 1', 'ALTER TABLE `campus_school` ADD COLUMN `managed` tinyint(1) NOT NULL DEFAULT 0');
PREPARE school_health FROM @ddl;
EXECUTE school_health;
DEALLOCATE PREPARE school_health;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'campus_school' AND COLUMN_NAME = 'probe_failures'),
  'SELECT 1', 'ALTER TABLE `campus_school` ADD COLUMN `probe_failures` int NOT NULL DEFAULT 0');
PREPARE school_health FROM @ddl;
EXECUTE school_health;
DEALLOCATE PREPARE school_health;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'campus_school' AND COLUMN_NAME = 'first_failure_at'),
  'SELECT 1', 'ALTER TABLE `campus_school` ADD COLUMN `first_failure_at` datetime(3) DEFAULT NULL');
PREPARE school_health FROM @ddl;
EXECUTE school_health;
DEALLOCATE PREPARE school_health;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'campus_school' AND COLUMN_NAME = 'last_pass_at'),
  'SELECT 1', 'ALTER TABLE `campus_school` ADD COLUMN `last_pass_at` datetime(3) DEFAULT NULL');
PREPARE school_health FROM @ddl;
EXECUTE school_health;
DEALLOCATE PREPARE school_health;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'campus_school' AND COLUMN_NAME = 'next_probe_at'),
  'SELECT 1', 'ALTER TABLE `campus_school` ADD COLUMN `next_probe_at` datetime(3) DEFAULT NULL');
PREPARE school_health FROM @ddl;
EXECUTE school_health;
DEALLOCATE PREPARE school_health;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'campus_school' AND COLUMN_NAME = 'last_result'),
  'SELECT 1', 'ALTER TABLE `campus_school` ADD COLUMN `last_result` varchar(32) DEFAULT NULL');
PREPARE school_health FROM @ddl;
EXECUTE school_health;
DEALLOCATE PREPARE school_health;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'campus_school' AND COLUMN_NAME = 'login_failures'),
  'SELECT 1', 'ALTER TABLE `campus_school` ADD COLUMN `login_failures` int NOT NULL DEFAULT 0');
PREPARE school_health FROM @ddl;
EXECUTE school_health;
DEALLOCATE PREPARE school_health;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'campus_school' AND COLUMN_NAME = 'last_login_failure_at'),
  'SELECT 1', 'ALTER TABLE `campus_school` ADD COLUMN `last_login_failure_at` datetime(3) DEFAULT NULL');
PREPARE school_health FROM @ddl;
EXECUTE school_health;
DEALLOCATE PREPARE school_health;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'campus_school' AND INDEX_NAME = 'idx_school_due'),
  'SELECT 1', 'ALTER TABLE `campus_school` ADD KEY `idx_school_due` (`managed`, `next_probe_at`, `school_id`)');
PREPARE school_health FROM @ddl;
EXECUTE school_health;
DEALLOCATE PREPARE school_health;
