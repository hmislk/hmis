-- Rollback v2.50.0: drop the ANALYZEREVENT table
-- WARNING: this deletes every analyzer event record. Deploy the previous
-- build first, because a build that maps this entity fails without the table.

SET @ae_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZEREVENT' LIMIT 1
);
SET @sql = IF(@ae_table IS NULL,
    'SELECT "SKIPPED: ANALYZEREVENT table not found" AS status',
    CONCAT('DROP TABLE ', @ae_table)
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Rollback v2.50.0 complete' AS status;
