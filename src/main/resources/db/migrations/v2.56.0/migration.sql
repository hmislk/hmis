-- Migration v2.56.0: DESIGNCOMPONENTDEPARTMENT and PATIENTFORMENTRYHISTORY tables (clinic forms)
--
-- Issue: #27576
--
-- New entities DesignComponentDepartment and PatientFormEntryHistory. Production has no DDL
-- generation, so run this BEFORE deploying a build that maps them. Creates two tables; changes
-- no data. Safe to re-run: a table is created only when missing.
-- The new columns on DESIGNCOMPONENT, CAPTURECOMPONENT and PATIENTFORMENTRY are not here: add them
-- with Admin > Missing Database Fields.
--
-- UNIVERSAL: the new tables are created in the same letter case as the existing WEBUSER table.
-- No foreign keys, like the other hand-made tables.

SELECT 'Migration v2.56.0 - clinic form tables' AS status;

SET @webuser_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'WEBUSER' LIMIT 1
);

SET @dcd_table = IF(HEX(@webuser_table) = HEX(UPPER(@webuser_table)), 'DESIGNCOMPONENTDEPARTMENT', 'designcomponentdepartment');
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'DESIGNCOMPONENTDEPARTMENT'
);
SET @sql = IF(@webuser_table IS NULL,
    'SELECT "SKIPPED: WEBUSER table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: DESIGNCOMPONENTDEPARTMENT already exists" AS status',
        CONCAT('CREATE TABLE IF NOT EXISTS ', @dcd_table, ' (',
            'ID BIGINT NOT NULL AUTO_INCREMENT, ',
            'DESIGNCOMPONENT_ID BIGINT DEFAULT NULL, ',
            'DEPARTMENT_ID BIGINT DEFAULT NULL, ',
            'RETIRED TINYINT(1) DEFAULT 0, ',
            'CREATER_ID BIGINT DEFAULT NULL, ',
            'CREATEDAT DATETIME DEFAULT NULL, ',
            'RETIRER_ID BIGINT DEFAULT NULL, ',
            'RETIREDAT DATETIME DEFAULT NULL, ',
            'PRIMARY KEY (ID), ',
            'KEY IDX_DESIGNCOMPONENTDEPARTMENT_FORM (DESIGNCOMPONENT_ID)) DEFAULT CHARSET=utf8mb4')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @pfeh_table = IF(HEX(@webuser_table) = HEX(UPPER(@webuser_table)), 'PATIENTFORMENTRYHISTORY', 'patientformentryhistory');
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'PATIENTFORMENTRYHISTORY'
);
SET @sql = IF(@webuser_table IS NULL,
    'SELECT "SKIPPED: WEBUSER table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: PATIENTFORMENTRYHISTORY already exists" AS status',
        CONCAT('CREATE TABLE IF NOT EXISTS ', @pfeh_table, ' (',
            'ID BIGINT NOT NULL AUTO_INCREMENT, ',
            'PATIENTFORMENTRY_ID BIGINT DEFAULT NULL, ',
            'SAVECOUNT INTEGER DEFAULT NULL, ',
            'SAVEDBY_ID BIGINT DEFAULT NULL, ',
            'SAVEDAT DATETIME DEFAULT NULL, ',
            'ANSWERSJSON LONGTEXT, ',
            'ACTION VARCHAR(255) DEFAULT NULL, ',
            'PRIMARY KEY (ID), ',
            'KEY IDX_PATIENTFORMENTRYHISTORY_ENTRY (PATIENTFORMENTRY_ID)) DEFAULT CHARSET=utf8mb4')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Migration v2.56.0 complete' AS status;
