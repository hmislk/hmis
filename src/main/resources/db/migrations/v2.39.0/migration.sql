-- Migration v2.39.0: PAYMENTSCHEME.MINIMUMBILLVALUE column
-- Issue: #26449
--
-- New field PaymentScheme.minimumBillValue (minimum bill gross total to qualify for the scheme
-- discount; NULL or 0 = no minimum). Changes no data. Safe to re-run: the column is added only
-- when missing.
--
-- UNIVERSAL: detects actual table-name case via INFORMATION_SCHEMA so this works on both
-- case-sensitive (Linux, lower_case_table_names=0) and case-insensitive (Windows/Azure) MySQL.

SELECT 'Migration v2.39.0 - PAYMENTSCHEME.MINIMUMBILLVALUE' AS status;

SET @ps_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'PAYMENTSCHEME' LIMIT 1
);
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'PAYMENTSCHEME' AND UPPER(COLUMN_NAME) = 'MINIMUMBILLVALUE'
);
SET @sql = IF(@ps_table IS NULL,
    'SELECT "SKIPPED: PAYMENTSCHEME table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: MINIMUMBILLVALUE already exists" AS status',
        CONCAT('ALTER TABLE ', @ps_table, ' ADD COLUMN MINIMUMBILLVALUE DOUBLE DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Migration v2.39.0 complete' AS status;
