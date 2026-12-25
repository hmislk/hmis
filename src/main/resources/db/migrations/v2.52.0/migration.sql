-- Migration v2.52.0: SMS.SENDINGSTARTEDAT (time a sender claimed a queued SMS)
-- Issue: #27066
--
-- The Sms entity maps the column below, and every Sms insert and load uses it. Production has
-- no DDL generation, so a database without it fails every Sms save and read.
-- Run this BEFORE deploying a build that maps it. Changes no data; the new column is nullable.
--
-- Safe to re-run: the column is added only when missing.
--
-- UNIVERSAL: detects actual table-name case via INFORMATION_SCHEMA so this works on both
-- case-sensitive (Linux, lower_case_table_names=0) and case-insensitive (Windows/Azure) MySQL.

SELECT 'Migration v2.52.0 - SMS.SENDINGSTARTEDAT' AS status;

SET @sms_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'SMS' LIMIT 1
);

SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'SMS' AND UPPER(COLUMN_NAME) = 'SENDINGSTARTEDAT'
);
SET @sql = IF(@sms_table IS NULL,
    'SELECT "SKIPPED: SMS table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: SENDINGSTARTEDAT already exists" AS status',
        CONCAT('ALTER TABLE ', @sms_table, ' ADD COLUMN SENDINGSTARTEDAT DATETIME DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Migration v2.52.0 complete' AS status;
