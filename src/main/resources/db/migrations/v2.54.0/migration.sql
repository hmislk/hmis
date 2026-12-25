-- Migration v2.54.0: ANALYZERTESTCONSUMPTION table (LIMS reagent rules by analyzer and test code)
--
-- Issue: #27241
--
-- New entity AnalyzerTestConsumption. Production has no DDL generation, so run this
-- BEFORE deploying a build that maps it. Creates one table; changes no data. Safe to re-run:
-- the table is created only when missing.
--
-- UNIVERSAL: detects actual table-name case via INFORMATION_SCHEMA so this works on both
-- case-sensitive (Linux, lower_case_table_names=0) and case-insensitive (Windows/Azure) MySQL.
-- The new table is created in the same case as the existing WEBUSER table (HEX makes the
-- comparison case-sensitive with every collation).
-- No foreign keys, like the other hand-made tables. utf8mb4, because an analyzer can send
-- a test code with letters that latin1 does not have.

SELECT 'Migration v2.54.0 - ANALYZERTESTCONSUMPTION table' AS status;

SET @webuser_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'WEBUSER' LIMIT 1
);

SET @atc_table = IF(HEX(@webuser_table) = HEX(UPPER(@webuser_table)), 'ANALYZERTESTCONSUMPTION', 'analyzertestconsumption');
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERTESTCONSUMPTION'
);
SET @sql = IF(@webuser_table IS NULL,
    'SELECT "SKIPPED: WEBUSER table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: ANALYZERTESTCONSUMPTION already exists" AS status',
        CONCAT('CREATE TABLE ', @atc_table, ' (',
            'ID BIGINT NOT NULL AUTO_INCREMENT, ',
            'MACHINE_ID BIGINT DEFAULT NULL, ',
            'TESTCODE VARCHAR(255) DEFAULT NULL, ',
            'REAGENT_ID BIGINT DEFAULT NULL, ',
            'USAGETYPE VARCHAR(255) DEFAULT NULL, ',
            'QUANTITY DOUBLE DEFAULT NULL, ',
            'UNIT_ID BIGINT DEFAULT NULL, ',
            'CREATER_ID BIGINT DEFAULT NULL, ',
            'CREATEDAT DATETIME DEFAULT NULL, ',
            'RETIRED TINYINT(1) DEFAULT 0, ',
            'RETIRER_ID BIGINT DEFAULT NULL, ',
            'RETIREDAT DATETIME DEFAULT NULL, ',
            'RETIRECOMMENTS VARCHAR(255) DEFAULT NULL, ',
            'PRIMARY KEY (ID), ',
            'KEY IDX_ANALYZERTESTCONSUMPTION_MACHINE (MACHINE_ID)) DEFAULT CHARSET=utf8mb4')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Migration v2.54.0 complete' AS status;
