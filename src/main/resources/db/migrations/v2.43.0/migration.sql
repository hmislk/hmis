-- Migration v2.43.0: OTPCODE.PATIENT_ID column (SMS code before redeeming Patient Points)
-- Issue: #25848
--
-- Entity OtpCode gets a link to the patient. A code that a patient must give before spending
-- Patient Points is stored with the patient. Staff codes keep this column NULL.
-- Run BEFORE deploying a build that maps OtpCode.patient. Changes no data.
-- Safe to re-run: the column and the index are added only when missing.
--
-- UNIVERSAL: detects actual table-name case via INFORMATION_SCHEMA so this works on both
-- case-sensitive (Linux, lower_case_table_names=0) and case-insensitive (Windows/Azure) MySQL.

SELECT 'Migration v2.43.0 - OTPCODE.PATIENT_ID column' AS status;

SET @otp_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'OTPCODE'
    LIMIT 1
);

SET @has_col = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @otp_table
      AND UPPER(COLUMN_NAME) = 'PATIENT_ID'
);
SET @sql = IF(@otp_table IS NULL,
    'SELECT "SKIPPED: OTPCODE table not found (run v2.23.0 first)" AS status',
    IF(@has_col > 0,
        'SELECT "SKIPPED: OTPCODE.PATIENT_ID already exists" AS status',
        CONCAT('ALTER TABLE ', @otp_table, ' ADD COLUMN PATIENT_ID BIGINT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_idx = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @otp_table
      AND INDEX_NAME = 'IDX_OTPCODE_PATIENT'
);
SET @has_col = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @otp_table
      AND UPPER(COLUMN_NAME) = 'PATIENT_ID'
);
SET @sql = IF(@otp_table IS NULL OR @has_col = 0,
    'SELECT "SKIPPED: no OTPCODE.PATIENT_ID column to index" AS status',
    IF(@has_idx > 0,
        'SELECT "SKIPPED: IDX_OTPCODE_PATIENT already exists" AS status',
        CONCAT('CREATE INDEX IDX_OTPCODE_PATIENT ON ', @otp_table, ' (PATIENT_ID)')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
