-- Rollback v2.48.0: drop the INVESTIGATIONCONSUMPTION table
-- WARNING: this deletes every investigation consumption record. Deploy the previous
-- build first, because a build that maps this entity fails without the table.

SET @ic_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'INVESTIGATIONCONSUMPTION' LIMIT 1
);
SET @sql = IF(@ic_table IS NULL,
    'SELECT "SKIPPED: INVESTIGATIONCONSUMPTION table not found" AS status',
    CONCAT('DROP TABLE ', @ic_table)
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Rollback v2.48.0 complete' AS status;
