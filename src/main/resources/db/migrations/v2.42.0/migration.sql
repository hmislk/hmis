-- Migration v2.42.0: PATIENTENCOUNTER.INTERIMBILLDISCOUNT and INTERIMDISCOUNTCOMMENT
-- Issue: #26526
--
-- The discount given at the Interim Bill is saved on the admission so the Final Bill can keep it.
-- Both columns are nullable; no data changes. Run BEFORE deploying a build that maps them.
-- Safe to re-run: each column is added only when missing.
--
-- UNIVERSAL: detects actual table-name case via INFORMATION_SCHEMA so this works on both
-- case-sensitive (Linux) and case-insensitive (Windows/Azure) MySQL.

SELECT 'Migration v2.42.0 - PATIENTENCOUNTER interim discount columns' AS status;

SET @enc_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'PATIENTENCOUNTER' LIMIT 1
);

-- STEP 1: INTERIMBILLDISCOUNT
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'PATIENTENCOUNTER' AND UPPER(COLUMN_NAME) = 'INTERIMBILLDISCOUNT'
);
SET @sql = IF(@enc_table IS NULL,
    'SELECT "SKIPPED: PATIENTENCOUNTER table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: INTERIMBILLDISCOUNT already exists" AS status',
        CONCAT('ALTER TABLE ', @enc_table, ' ADD COLUMN INTERIMBILLDISCOUNT DOUBLE DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- STEP 2: INTERIMDISCOUNTCOMMENT
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'PATIENTENCOUNTER' AND UPPER(COLUMN_NAME) = 'INTERIMDISCOUNTCOMMENT'
);
SET @sql = IF(@enc_table IS NULL,
    'SELECT "SKIPPED: PATIENTENCOUNTER table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: INTERIMDISCOUNTCOMMENT already exists" AS status',
        CONCAT('ALTER TABLE ', @enc_table, ' ADD COLUMN INTERIMDISCOUNTCOMMENT VARCHAR(500) DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Migration v2.42.0 complete' AS status;
