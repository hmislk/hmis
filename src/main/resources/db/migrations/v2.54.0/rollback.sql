-- Rollback v2.54.0: drop the ANALYZERTESTCONSUMPTION table
-- WARNING: this deletes every analyzer reagent rule. Deploy the previous
-- build first, because a build that maps this entity fails without the table.

SET @atc_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERTESTCONSUMPTION' LIMIT 1
);
SET @sql = IF(@atc_table IS NULL,
    'SELECT "SKIPPED: ANALYZERTESTCONSUMPTION table not found" AS status',
    CONCAT('DROP TABLE ', @atc_table)
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Rollback v2.54.0 complete' AS status;
