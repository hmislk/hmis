-- Migration v2.46.0: BILL.NEEDSPECIALATTENTION that shipped without a migration
-- Issue: #26790
--
-- Bill.needSpecialAttention (boolean) maps BILL.NEEDSPECIALATTENTION. There is no DDL generation,
-- so a database without the column fails every Bill query. Run this by hand BEFORE deploying a
-- build that maps it. A newly added column gives existing rows false (default 0).
--
-- Safe to re-run: the column is added only when missing.
--
-- UNIVERSAL: detects actual table-name case via INFORMATION_SCHEMA so this works on both
-- case-sensitive (Linux, lower_case_table_names=0) and case-insensitive (Windows/Azure) MySQL.

SELECT 'Migration v2.46.0 - BILL.NEEDSPECIALATTENTION' AS status;

SET @bill_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'BILL' LIMIT 1
);

SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'BILL' AND UPPER(COLUMN_NAME) = 'NEEDSPECIALATTENTION'
);
SET @sql = IF(@bill_table IS NULL,
    'SELECT ''SKIPPED: BILL table not found'' AS status',
    IF(@exists > 0,
        'SELECT ''SKIPPED: NEEDSPECIALATTENTION already exists'' AS status',
        CONCAT('ALTER TABLE ', @bill_table, ' ADD COLUMN NEEDSPECIALATTENTION TINYINT(1) NOT NULL DEFAULT 0')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Migration v2.46.0 completed' AS status;
