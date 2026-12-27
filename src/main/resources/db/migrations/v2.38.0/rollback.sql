-- Rollback v2.38.0: drop the APPLICATIONERROR table
-- Issue: #26396
-- WARNING: this deletes every saved error record. Deploy the previous build first, because a
-- build that maps ApplicationError fails on the error page without the table.

SET @ae_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'APPLICATIONERROR' LIMIT 1
);
SET @sql = IF(@ae_table IS NULL,
    'SELECT "SKIPPED: APPLICATIONERROR table not found" AS status',
    CONCAT('DROP TABLE ', @ae_table)
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Rollback v2.38.0 complete' AS status;
