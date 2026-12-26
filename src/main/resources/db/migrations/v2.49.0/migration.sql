-- Migration v2.49.0: SMS.SESSIONINSTANCE_ID (link of a doctor reminder SMS to its session)
-- Issue: #27089
--
-- The Sms entity maps the column below. The doctor reminder check reads it, and every Sms load
-- selects it. Production has no DDL generation, so a database without it fails every Sms read.
-- Run this BEFORE deploying a build that maps it. Changes no data; the new column is nullable.
--
-- Safe to re-run: the column and the index are added only when missing.
--
-- UNIVERSAL: detects actual table-name case via INFORMATION_SCHEMA so this works on both
-- case-sensitive (Linux, lower_case_table_names=0) and case-insensitive (Windows/Azure) MySQL.

SELECT 'Migration v2.49.0 - SMS.SESSIONINSTANCE_ID' AS status;

SET @sms_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'SMS' LIMIT 1
);

-- STEP 1: SESSIONINSTANCE_ID column
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'SMS' AND UPPER(COLUMN_NAME) = 'SESSIONINSTANCE_ID'
);
SET @sql = IF(@sms_table IS NULL,
    'SELECT "SKIPPED: SMS table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: SESSIONINSTANCE_ID already exists" AS status',
        CONCAT('ALTER TABLE ', @sms_table, ' ADD COLUMN SESSIONINSTANCE_ID BIGINT DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- STEP 2: index for the reminder check
SET @idx_exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'SMS' AND UPPER(INDEX_NAME) = 'IDX_SMS_SESSIONINSTANCE'
);
SET @sql = IF(@sms_table IS NULL,
    'SELECT "SKIPPED: SMS table not found" AS status',
    IF(@idx_exists > 0,
        'SELECT "SKIPPED: IDX_SMS_SESSIONINSTANCE already exists" AS status',
        CONCAT('ALTER TABLE ', @sms_table, ' ADD KEY IDX_SMS_SESSIONINSTANCE (SESSIONINSTANCE_ID)')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Migration v2.49.0 complete' AS status;
