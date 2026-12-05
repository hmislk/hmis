-- Rollback v2.44.0: drop PAYMENTSCHEME.FLATRATE
-- Issue: #26591
-- WARNING: this deletes the Flat Rate ticks saved on schemes. Deploy the previous build first.

SET @ps_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'PAYMENTSCHEME' LIMIT 1
);
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'PAYMENTSCHEME' AND UPPER(COLUMN_NAME) = 'FLATRATE'
);
SET @sql = IF(@ps_table IS NULL OR @exists = 0,
    'SELECT "SKIPPED: column not found" AS status',
    CONCAT('ALTER TABLE ', @ps_table, ' DROP COLUMN FLATRATE')
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Rollback v2.44.0 complete' AS status;
