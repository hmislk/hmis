-- Migration v2.44.0: PAYMENTSCHEME.FLATRATE column
-- Issue: #26591
--
-- New field PaymentScheme.flatRate (the discount scheme gives one flat rate per payment method;
-- NULL or 0 = item, category and department rates). Changes no data. Safe to re-run: the column
-- is added only when missing.
--
-- UNIVERSAL: detects actual table-name case via INFORMATION_SCHEMA so this works on both
-- case-sensitive (Linux, lower_case_table_names=0) and case-insensitive (Windows/Azure) MySQL.

SELECT 'Migration v2.44.0 - PAYMENTSCHEME.FLATRATE' AS status;

SET @ps_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'PAYMENTSCHEME' LIMIT 1
);
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'PAYMENTSCHEME' AND UPPER(COLUMN_NAME) = 'FLATRATE'
);
SET @sql = IF(@ps_table IS NULL,
    'SELECT "SKIPPED: PAYMENTSCHEME table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: FLATRATE already exists" AS status',
        CONCAT('ALTER TABLE ', @ps_table, ' ADD COLUMN FLATRATE TINYINT(1) DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Migration v2.44.0 complete' AS status;
