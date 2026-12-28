-- Migration v2.50.0: ANALYZEREVENT table (LIMS analyzer event log)
--
-- New entity AnalyzerEvent. Production has no DDL generation, so run this
-- BEFORE deploying a build that maps it. Creates one table; changes no data. Safe to re-run:
-- the table is created only when missing.
--
-- UNIVERSAL: detects actual table-name case via INFORMATION_SCHEMA so this works on both
-- case-sensitive (Linux, lower_case_table_names=0) and case-insensitive (Windows/Azure) MySQL.
-- The new table is created in the same case as the existing WEBUSER table.
-- No foreign keys, like the other hand-made tables.

SELECT 'Migration v2.50.0 - ANALYZEREVENT table' AS status;

SET @webuser_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'WEBUSER' LIMIT 1
);

SET @ae_table = IF(@webuser_table = UPPER(@webuser_table), 'ANALYZEREVENT', 'analyzerevent');
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZEREVENT'
);
SET @sql = IF(@webuser_table IS NULL,
    'SELECT "SKIPPED: WEBUSER table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: ANALYZEREVENT already exists" AS status',
        CONCAT('CREATE TABLE ', @ae_table, ' (',
            'ID BIGINT NOT NULL AUTO_INCREMENT, ',
            'ANALYZER_ID BIGINT DEFAULT NULL, ',
            'EVENTTYPE VARCHAR(255) DEFAULT NULL, ',
            'EVENTAT DATETIME DEFAULT NULL, ',
            'DEPARTMENT_ID BIGINT DEFAULT NULL, ',
            'INSTITUTION_ID BIGINT DEFAULT NULL, ',
            'COMMENTS VARCHAR(255) DEFAULT NULL, ',
            'CREATER_ID BIGINT DEFAULT NULL, ',
            'CREATEDAT DATETIME DEFAULT NULL, ',
            'RETIRED TINYINT(1) DEFAULT 0, ',
            'RETIRER_ID BIGINT DEFAULT NULL, ',
            'RETIREDAT DATETIME DEFAULT NULL, ',
            'RETIRECOMMENTS VARCHAR(255) DEFAULT NULL, ',
            'PRIMARY KEY (ID), ',
            'KEY IDX_ANALYZEREVENT_ANALYZER_EVENTAT (ANALYZER_ID, EVENTAT), ',
            'KEY IDX_ANALYZEREVENT_DEPARTMENT_EVENTAT (DEPARTMENT_ID, EVENTAT))')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Migration v2.50.0 complete' AS status;
