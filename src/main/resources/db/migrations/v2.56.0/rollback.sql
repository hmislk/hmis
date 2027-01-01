-- Rollback v2.56.0: drop the clinic form tables
-- WARNING: this deletes the department limits of forms and the whole save history
-- of clinic forms. Deploy the previous build first, because a build that maps
-- these entities fails without the tables.

SET @dcd_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'DESIGNCOMPONENTDEPARTMENT' LIMIT 1
);
SET @sql = IF(@dcd_table IS NULL,
    'SELECT "SKIPPED: DESIGNCOMPONENTDEPARTMENT table not found" AS status',
    CONCAT('DROP TABLE ', @dcd_table)
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @pfeh_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'PATIENTFORMENTRYHISTORY' LIMIT 1
);
SET @sql = IF(@pfeh_table IS NULL,
    'SELECT "SKIPPED: PATIENTFORMENTRYHISTORY table not found" AS status',
    CONCAT('DROP TABLE ', @pfeh_table)
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Rollback v2.56.0 complete' AS status;
