-- Rollback v2.45.0: drop LOYALTYPOINTENTRY.REVERSEDENTRY_ID and its index
-- WARNING: deletes the links between cancel, return and give-back rows and the rows they reverse.
-- Roll back only together with a build that no longer maps LoyaltyPointEntry.reversedEntry,
-- or every points query fails.

SELECT 'Rollback v2.45.0 - drop LOYALTYPOINTENTRY.REVERSEDENTRY_ID' AS status;

SET @lpe_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'LOYALTYPOINTENTRY'
    LIMIT 1
);

SET @has_idx = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @lpe_table
      AND INDEX_NAME = 'IDX_LOYALTYPOINTENTRY_REVERSED'
);
SET @sql = IF(@lpe_table IS NULL OR @has_idx = 0,
    'SELECT "SKIPPED: IDX_LOYALTYPOINTENTRY_REVERSED not found" AS status',
    CONCAT('DROP INDEX IDX_LOYALTYPOINTENTRY_REVERSED ON ', @lpe_table)
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_col = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @lpe_table
      AND UPPER(COLUMN_NAME) = 'REVERSEDENTRY_ID'
);
SET @sql = IF(@lpe_table IS NULL OR @has_col = 0,
    'SELECT "SKIPPED: LOYALTYPOINTENTRY.REVERSEDENTRY_ID not found" AS status',
    CONCAT('ALTER TABLE ', @lpe_table, ' DROP COLUMN REVERSEDENTRY_ID')
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
