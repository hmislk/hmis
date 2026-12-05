-- Rollback v2.39.0: drop PAYMENTSCHEME.MINIMUMBILLVALUE
-- Issue: #26449
-- WARNING: this deletes the minimum bill values saved on schemes. Deploy the previous build first.

SET @ps_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'PAYMENTSCHEME' LIMIT 1
);
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'PAYMENTSCHEME' AND UPPER(COLUMN_NAME) = 'MINIMUMBILLVALUE'
);
SET @sql = IF(@ps_table IS NULL OR @exists = 0,
    'SELECT "SKIPPED: column not found" AS status',
    CONCAT('ALTER TABLE ', @ps_table, ' DROP COLUMN MINIMUMBILLVALUE')
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Rollback v2.39.0 complete' AS status;
