-- Migration v2.53.0: LABCONTROLMATERIAL, LABCONTROLLOT and LABCONTROLTARGET tables (laboratory quality control)
--
-- New entities LabControlMaterial, LabControlLot and LabControlTarget. Production has no DDL
-- generation, so run this BEFORE deploying a build that maps them. Creates three tables and
-- changes no data. Safe to re-run: each table is created only when missing.
--
-- UNIVERSAL: detects actual table-name case via INFORMATION_SCHEMA so this works on both
-- case-sensitive (Linux, lower_case_table_names=0) and case-insensitive (Windows/Azure) MySQL.
-- The new tables are created in the same case as the existing WEBUSER table (HEX makes the
-- comparison case-sensitive with every collation).
-- No foreign keys, like the other hand-made tables.
-- utf8mb4: a test code or a unit can have a Greek letter, and some databases have latin1 as default.

SELECT 'Migration v2.53.0 - laboratory control material, lot and target tables' AS status;

SET @webuser_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'WEBUSER' LIMIT 1
);

-- Step 1: LABCONTROLMATERIAL
SET @lcm_table = IF(HEX(@webuser_table) = HEX(UPPER(@webuser_table)), 'LABCONTROLMATERIAL', 'labcontrolmaterial');
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'LABCONTROLMATERIAL'
);
SET @sql = IF(@webuser_table IS NULL,
    'SELECT "SKIPPED: WEBUSER table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: LABCONTROLMATERIAL already exists" AS status',
        CONCAT('CREATE TABLE ', @lcm_table, ' (',
            'ID BIGINT NOT NULL AUTO_INCREMENT, ',
            'NAME VARCHAR(255) DEFAULT NULL, ',
            'MANUFACTURER VARCHAR(255) DEFAULT NULL, ',
            'MATERIALTYPE VARCHAR(255) DEFAULT NULL, ',
            'CREATER_ID BIGINT DEFAULT NULL, ',
            'CREATEDAT DATETIME DEFAULT NULL, ',
            'RETIRED TINYINT(1) DEFAULT 0, ',
            'RETIRER_ID BIGINT DEFAULT NULL, ',
            'RETIREDAT DATETIME DEFAULT NULL, ',
            'RETIRECOMMENTS VARCHAR(255) DEFAULT NULL, ',
            'PRIMARY KEY (ID)) DEFAULT CHARSET=utf8mb4')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 2: LABCONTROLLOT
SET @lcl_table = IF(HEX(@webuser_table) = HEX(UPPER(@webuser_table)), 'LABCONTROLLOT', 'labcontrollot');
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'LABCONTROLLOT'
);
SET @sql = IF(@webuser_table IS NULL,
    'SELECT "SKIPPED: WEBUSER table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: LABCONTROLLOT already exists" AS status',
        CONCAT('CREATE TABLE ', @lcl_table, ' (',
            'ID BIGINT NOT NULL AUTO_INCREMENT, ',
            'MATERIAL_ID BIGINT DEFAULT NULL, ',
            'LOTNUMBER VARCHAR(255) DEFAULT NULL, ',
            'EXPIRYDATE DATE DEFAULT NULL, ',
            'CONTROLLEVEL VARCHAR(255) DEFAULT NULL, ',
            'REGISTEREDSAMPLENUMBER VARCHAR(255) DEFAULT NULL, ',
            'OPENDATE DATE DEFAULT NULL, ',
            'ACTIVE TINYINT(1) DEFAULT 0, ',
            'CREATER_ID BIGINT DEFAULT NULL, ',
            'CREATEDAT DATETIME DEFAULT NULL, ',
            'RETIRED TINYINT(1) DEFAULT 0, ',
            'RETIRER_ID BIGINT DEFAULT NULL, ',
            'RETIREDAT DATETIME DEFAULT NULL, ',
            'RETIRECOMMENTS VARCHAR(255) DEFAULT NULL, ',
            'PRIMARY KEY (ID), ',
            'KEY IDX_LABCONTROLLOT_MATERIAL (MATERIAL_ID)) DEFAULT CHARSET=utf8mb4')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 3: LABCONTROLTARGET
SET @lct_table = IF(HEX(@webuser_table) = HEX(UPPER(@webuser_table)), 'LABCONTROLTARGET', 'labcontroltarget');
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'LABCONTROLTARGET'
);
SET @sql = IF(@webuser_table IS NULL,
    'SELECT "SKIPPED: WEBUSER table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: LABCONTROLTARGET already exists" AS status',
        CONCAT('CREATE TABLE ', @lct_table, ' (',
            'ID BIGINT NOT NULL AUTO_INCREMENT, ',
            'CONTROLLOT_ID BIGINT DEFAULT NULL, ',
            'DEPARTMENTANALYZER_ID BIGINT DEFAULT NULL, ',
            'TESTCODE VARCHAR(255) DEFAULT NULL, ',
            'UNIT VARCHAR(255) DEFAULT NULL, ',
            'TARGETMEAN DOUBLE DEFAULT NULL, ',
            'TARGETSD DOUBLE DEFAULT NULL, ',
            'SOURCE VARCHAR(255) DEFAULT NULL, ',
            'FROMDATE DATETIME DEFAULT NULL, ',
            'CREATER_ID BIGINT DEFAULT NULL, ',
            'CREATEDAT DATETIME DEFAULT NULL, ',
            'RETIRED TINYINT(1) DEFAULT 0, ',
            'RETIRER_ID BIGINT DEFAULT NULL, ',
            'RETIREDAT DATETIME DEFAULT NULL, ',
            'RETIRECOMMENTS VARCHAR(255) DEFAULT NULL, ',
            'PRIMARY KEY (ID), ',
            'KEY IDX_LABCONTROLTARGET_LOT_ANALYZER_FROM (CONTROLLOT_ID, DEPARTMENTANALYZER_ID, FROMDATE)) DEFAULT CHARSET=utf8mb4')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Migration v2.53.0 complete' AS status;
