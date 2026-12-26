-- Rollback v2.53.0: drop the LABCONTROLTARGET, LABCONTROLLOT and LABCONTROLMATERIAL tables
-- WARNING: this deletes every control material, lot and target. Deploy the previous
-- build first, because a build that maps these entities fails without the tables.

SET @lct_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'LABCONTROLTARGET' LIMIT 1
);
SET @sql = IF(@lct_table IS NULL,
    'SELECT "SKIPPED: LABCONTROLTARGET table not found" AS status',
    CONCAT('DROP TABLE ', @lct_table)
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @lcl_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'LABCONTROLLOT' LIMIT 1
);
SET @sql = IF(@lcl_table IS NULL,
    'SELECT "SKIPPED: LABCONTROLLOT table not found" AS status',
    CONCAT('DROP TABLE ', @lcl_table)
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @lcm_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'LABCONTROLMATERIAL' LIMIT 1
);
SET @sql = IF(@lcm_table IS NULL,
    'SELECT "SKIPPED: LABCONTROLMATERIAL table not found" AS status',
    CONCAT('DROP TABLE ', @lcm_table)
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Rollback v2.53.0 complete' AS status;
