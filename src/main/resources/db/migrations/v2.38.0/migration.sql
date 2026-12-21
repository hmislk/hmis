-- Migration v2.38.0: APPLICATIONERROR table (errors shown on the general error page)
-- Issue: #26396
--
-- New entity ApplicationError. Production has no DDL generation, so run this BEFORE deploying a
-- build that maps it. Creates one table; changes no data. Safe to re-run: the table is created
-- only when missing.
--
-- UNIVERSAL: detects actual table-name case via INFORMATION_SCHEMA so this works on both
-- case-sensitive (Linux, lower_case_table_names=0) and case-insensitive (Windows/Azure) MySQL.
-- The new table is created in the same case as the existing WEBUSER table.
-- No foreign keys, like the other hand-made tables, so the order of tables never matters.

SELECT 'Migration v2.38.0 - APPLICATIONERROR table' AS status;

SET @webuser_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'WEBUSER' LIMIT 1
);
SET @ae_table = IF(@webuser_table = UPPER(@webuser_table), 'APPLICATIONERROR', 'applicationerror');
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'APPLICATIONERROR'
);

SET @sql = IF(@webuser_table IS NULL,
    'SELECT "SKIPPED: WEBUSER table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: APPLICATIONERROR already exists" AS status',
        CONCAT('CREATE TABLE ', @ae_table, ' (',
            'ID BIGINT NOT NULL AUTO_INCREMENT, ',
            'REFERENCENO VARCHAR(30) DEFAULT NULL, ',
            'ERRORTIME DATETIME DEFAULT NULL, ',
            'LASTOCCURREDAT DATETIME DEFAULT NULL, ',
            'OCCURRENCECOUNT INT DEFAULT 1, ',
            'WEBUSER_ID BIGINT DEFAULT NULL, ',
            'DEPARTMENT_ID BIGINT DEFAULT NULL, ',
            'INSTITUTION_ID BIGINT DEFAULT NULL, ',
            'REQUESTURI VARCHAR(1000) DEFAULT NULL, ',
            'STATUSCODE VARCHAR(20) DEFAULT NULL, ',
            'EXCEPTIONTYPE VARCHAR(500) DEFAULT NULL, ',
            'MESSAGE LONGTEXT, ',
            'STACKTRACE LONGTEXT, ',
            'USERAGENT VARCHAR(500) DEFAULT NULL, ',
            'REPORTEDBYUSER TINYINT(1) DEFAULT 0, ',
            'USERNOTE LONGTEXT, ',
            'REPORTEDAT DATETIME DEFAULT NULL, ',
            'STATUS VARCHAR(255) DEFAULT NULL, ',
            'PRIMARY KEY (ID), ',
            'UNIQUE KEY UK_APPLICATIONERROR_REFERENCENO (REFERENCENO), ',
            'KEY IDX_APPLICATIONERROR_LASTOCCURREDAT (LASTOCCURREDAT))')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Migration v2.38.0 complete' AS status;
