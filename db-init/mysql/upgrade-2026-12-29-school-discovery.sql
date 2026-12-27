-- Apply after school health. Existing rows have no discovery origin.
USE `gdeiassistant`;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'campus_school' AND COLUMN_NAME = 'origin'),
  'SELECT 1', 'ALTER TABLE `campus_school` ADD COLUMN `origin` varchar(16) DEFAULT NULL');
PREPARE school_discovery FROM @ddl;
EXECUTE school_discovery;
DEALLOCATE PREPARE school_discovery;

CREATE TABLE IF NOT EXISTS `campus_school_domain` (
  `domain` varchar(70) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `name` varchar(128) NOT NULL,
  `seen_at` datetime NOT NULL,
  PRIMARY KEY (`domain`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin;
