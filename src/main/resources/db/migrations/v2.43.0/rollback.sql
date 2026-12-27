-- Rollback v2.43.0: drop OTPCODE.PATIENT_ID and its index
-- WARNING: deletes the link between patient codes and patients. Roll back only together with
-- a build that no longer maps OtpCode.patient, or every SMS code query fails.

SELECT 'Rollback v2.43.0 - drop OTPCODE.PATIENT_ID' AS status;

SET @otp_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'OTPCODE'
    LIMIT 1
);

SET @has_idx = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @otp_table
      AND INDEX_NAME = 'IDX_OTPCODE_PATIENT'
);
SET @sql = IF(@otp_table IS NULL OR @has_idx = 0,
    'SELECT "SKIPPED: IDX_OTPCODE_PATIENT not found" AS status',
    CONCAT('DROP INDEX IDX_OTPCODE_PATIENT ON ', @otp_table)
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_col = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @otp_table
      AND UPPER(COLUMN_NAME) = 'PATIENT_ID'
);
SET @sql = IF(@otp_table IS NULL OR @has_col = 0,
    'SELECT "SKIPPED: OTPCODE.PATIENT_ID not found" AS status',
    CONCAT('ALTER TABLE ', @otp_table, ' DROP COLUMN PATIENT_ID')
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
