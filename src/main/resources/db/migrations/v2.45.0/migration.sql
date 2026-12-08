-- Migration v2.45.0: LOYALTYPOINTENTRY.REVERSEDENTRY_ID column and backfill
-- Issue: #26626
--
-- A cancel, return or give-back row points to the row it reverses. An unmerge moves the
-- reversing rows together with the rows it moves back. Run BEFORE deploying a build that
-- maps LoyaltyPointEntry.reversedEntry.
-- Safe to re-run: the column and the index are added only when missing, and the backfill
-- sets only rows where REVERSEDENTRY_ID is NULL.
--
-- UNIVERSAL: detects actual table-name case via INFORMATION_SCHEMA so this works on both
-- case-sensitive (Linux, lower_case_table_names=0) and case-insensitive (Windows/Azure) MySQL.

SELECT 'Migration v2.45.0 - LOYALTYPOINTENTRY.REVERSEDENTRY_ID column' AS status;

SET @lpe_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'LOYALTYPOINTENTRY'
    LIMIT 1
);

SET @has_col = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @lpe_table
      AND UPPER(COLUMN_NAME) = 'REVERSEDENTRY_ID'
);
SET @sql = IF(@lpe_table IS NULL,
    'SELECT "SKIPPED: LOYALTYPOINTENTRY table not found" AS status',
    IF(@has_col > 0,
        'SELECT "SKIPPED: LOYALTYPOINTENTRY.REVERSEDENTRY_ID already exists" AS status',
        CONCAT('ALTER TABLE ', @lpe_table, ' ADD COLUMN REVERSEDENTRY_ID BIGINT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_idx = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @lpe_table
      AND INDEX_NAME = 'IDX_LOYALTYPOINTENTRY_REVERSED'
);
SET @has_col = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @lpe_table
      AND UPPER(COLUMN_NAME) = 'REVERSEDENTRY_ID'
);
SET @sql = IF(@lpe_table IS NULL OR @has_col = 0,
    'SELECT "SKIPPED: no LOYALTYPOINTENTRY.REVERSEDENTRY_ID column to index" AS status',
    IF(@has_idx > 0,
        'SELECT "SKIPPED: IDX_LOYALTYPOINTENTRY_REVERSED already exists" AS status',
        CONCAT('CREATE INDEX IDX_LOYALTYPOINTENTRY_REVERSED ON ', @lpe_table, ' (REVERSEDENTRY_ID)')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Backfill. EntryType is stored as the enum name (@Enumerated STRING).
-- A cancel or return row is linked to the single EARN row of the same bill (earn types)
-- or the single REDEEM row of the same bill (redeem types). No match or more than one match:
-- the row stays NULL. Rows with no bill (a give-back after a failed save) stay NULL.
-- The derived table lists the bills that have exactly one row of the target type.
SET @has_col = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @lpe_table
      AND UPPER(COLUMN_NAME) = 'REVERSEDENTRY_ID'
);

SET @sql = IF(@lpe_table IS NULL OR @has_col = 0,
    'SELECT "SKIPPED: nothing to backfill (earn rows)" AS status',
    CONCAT('UPDATE ', @lpe_table, ' c JOIN (',
        'SELECT BILL_ID, MIN(ID) AS target_id FROM ', @lpe_table,
        ' WHERE ENTRYTYPE = ''EARN'' AND BILL_ID IS NOT NULL GROUP BY BILL_ID HAVING COUNT(*) = 1',
        ') u ON u.BILL_ID = c.BILL_ID ',
        'SET c.REVERSEDENTRY_ID = u.target_id ',
        'WHERE c.REVERSEDENTRY_ID IS NULL AND c.ENTRYTYPE IN (''EARN_CANCEL'', ''EARN_RETURN'')')
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = IF(@lpe_table IS NULL OR @has_col = 0,
    'SELECT "SKIPPED: nothing to backfill (redeem rows)" AS status',
    CONCAT('UPDATE ', @lpe_table, ' c JOIN (',
        'SELECT BILL_ID, MIN(ID) AS target_id FROM ', @lpe_table,
        ' WHERE ENTRYTYPE = ''REDEEM'' AND BILL_ID IS NOT NULL GROUP BY BILL_ID HAVING COUNT(*) = 1',
        ') u ON u.BILL_ID = c.BILL_ID ',
        'SET c.REVERSEDENTRY_ID = u.target_id ',
        'WHERE c.REVERSEDENTRY_ID IS NULL AND c.ENTRYTYPE IN (''REDEEM_CANCEL'', ''REDEEM_RETURN'')')
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Report: cancel and return rows that still have no link (no match, more than one match, or
-- no bill). The team can check them.
SET @sql = IF(@lpe_table IS NULL OR @has_col = 0,
    'SELECT "SKIPPED: no report" AS status',
    CONCAT('SELECT COUNT(*) AS cancel_or_return_rows_without_link FROM ', @lpe_table,
        ' WHERE REVERSEDENTRY_ID IS NULL AND ENTRYTYPE IN ',
        '(''EARN_CANCEL'', ''EARN_RETURN'', ''REDEEM_CANCEL'', ''REDEEM_RETURN'')')
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
