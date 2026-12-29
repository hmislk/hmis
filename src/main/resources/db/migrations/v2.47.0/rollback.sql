-- Rollback v2.47.0: drop the ANALYZERCONSUMPTION table
-- WARNING: this deletes every analyzer consumption record. Deploy the previous
-- build first, because a build that maps this entity fails without the table.

SET @ac_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERCONSUMPTION' LIMIT 1
);
SET @sql = IF(@ac_table IS NULL,
    'SELECT "SKIPPED: ANALYZERCONSUMPTION table not found" AS status',
    CONCAT('DROP TABLE ', @ac_table)
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Rollback v2.47.0 complete' AS status;
