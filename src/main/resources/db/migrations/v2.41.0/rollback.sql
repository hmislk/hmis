-- Rollback v2.41.0: drop the LOYALTYRATE and LOYALTYPOINTENTRY tables
-- Issue: #25848
-- WARNING: this deletes every loyalty rate and every points ledger row. Deploy the previous
-- build first, because a build that maps these entities fails without the tables.

SET @lr_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'LOYALTYRATE' LIMIT 1
);
SET @sql = IF(@lr_table IS NULL,
    'SELECT "SKIPPED: LOYALTYRATE table not found" AS status',
    CONCAT('DROP TABLE ', @lr_table)
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @le_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'LOYALTYPOINTENTRY' LIMIT 1
);
SET @sql = IF(@le_table IS NULL,
    'SELECT "SKIPPED: LOYALTYPOINTENTRY table not found" AS status',
    CONCAT('DROP TABLE ', @le_table)
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Rollback v2.41.0 complete' AS status;
