-- Migration v2.41.0: LOYALTYRATE and LOYALTYPOINTENTRY tables (loyalty points)
-- Issue: #25848
--
-- New entities LoyaltyRate and LoyaltyPointEntry. Production has no DDL generation, so run this
-- BEFORE deploying a build that maps them. Creates two tables; changes no data. Safe to re-run:
-- each table is created only when missing.
--
-- UNIVERSAL: detects actual table-name case via INFORMATION_SCHEMA so this works on both
-- case-sensitive (Linux, lower_case_table_names=0) and case-insensitive (Windows/Azure) MySQL.
-- The new tables are created in the same case as the existing WEBUSER table.
-- No foreign keys, like the other hand-made tables, so the order of tables never matters.

SELECT 'Migration v2.41.0 - LOYALTYRATE and LOYALTYPOINTENTRY tables' AS status;

SET @webuser_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'WEBUSER' LIMIT 1
);

-- LOYALTYRATE
SET @lr_table = IF(@webuser_table = UPPER(@webuser_table), 'LOYALTYRATE', 'loyaltyrate');
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'LOYALTYRATE'
);
SET @sql = IF(@webuser_table IS NULL,
    'SELECT "SKIPPED: WEBUSER table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: LOYALTYRATE already exists" AS status',
        CONCAT('CREATE TABLE ', @lr_table, ' (',
            'ID BIGINT NOT NULL AUTO_INCREMENT, ',
            'MEMBERSHIPSCHEME_ID BIGINT DEFAULT NULL, ',
            'BILLTYPEATOMIC VARCHAR(255) DEFAULT NULL, ',
            'RATEPERCENT DOUBLE DEFAULT 0, ',
            'RETIRED TINYINT(1) DEFAULT 0, ',
            'RETIRER_ID BIGINT DEFAULT NULL, ',
            'RETIREDAT DATETIME DEFAULT NULL, ',
            'CREATER_ID BIGINT DEFAULT NULL, ',
            'CREATEDAT DATETIME DEFAULT NULL, ',
            'PRIMARY KEY (ID), ',
            'KEY IDX_LOYALTYRATE_SCHEME (MEMBERSHIPSCHEME_ID))')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- LOYALTYPOINTENTRY
SET @le_table = IF(@webuser_table = UPPER(@webuser_table), 'LOYALTYPOINTENTRY', 'loyaltypointentry');
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'LOYALTYPOINTENTRY'
);
SET @sql = IF(@webuser_table IS NULL,
    'SELECT "SKIPPED: WEBUSER table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: LOYALTYPOINTENTRY already exists" AS status',
        CONCAT('CREATE TABLE ', @le_table, ' (',
            'ID BIGINT NOT NULL AUTO_INCREMENT, ',
            'PATIENT_ID BIGINT DEFAULT NULL, ',
            'BILL_ID BIGINT DEFAULT NULL, ',
            'REFERENCEBILL_ID BIGINT DEFAULT NULL, ',
            'ENTRYTYPE VARCHAR(255) DEFAULT NULL, ',
            'POINTS BIGINT NOT NULL DEFAULT 0, ',
            'CREATEDAT DATETIME DEFAULT NULL, ',
            'CREATER_ID BIGINT DEFAULT NULL, ',
            'DEPARTMENT_ID BIGINT DEFAULT NULL, ',
            'INSTITUTION_ID BIGINT DEFAULT NULL, ',
            'COMMENTS VARCHAR(255) DEFAULT NULL, ',
            'PRIMARY KEY (ID), ',
            'KEY IDX_LOYALTYPOINTENTRY_PATIENT (PATIENT_ID), ',
            'KEY IDX_LOYALTYPOINTENTRY_BILL (BILL_ID))')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Migration v2.41.0 complete' AS status;
