-- Migration v2.37.0: widen AGENTHISTORY.AGENCY_ID to BIGINT where it is not BIGINT
-- Issue: #26357
--
-- AgentHistory.agency is a ManyToOne to Institution, so AGENCY_ID must hold an INSTITUTION.ID (BIGINT).
-- Some databases have AGENCY_ID as SMALLINT. An Institution id above 32767 then fails to save in an
-- agent or collecting-centre credit history row. This script widens only AGENCY_ID, and only when
-- its current type is not BIGINT. The type change keeps all row values, the NULL setting and the indexes.
--
-- Foreign key: MySQL does not allow a type change on a column that a foreign key uses. If a
-- foreign key exists on AGENCY_ID, the script drops it, widens the column, and adds the same
-- constraint again (same name, same parent column, same ON DELETE / ON UPDATE rules).
--
-- If the foreign key parent column is not BIGINT, the script changes nothing and prints a SKIPPED
-- status: widen that column and AGENCY_ID by hand.
--
-- Safe to re-run: when AGENCY_ID is already BIGINT, nothing changes.
--
-- UNIVERSAL: detects actual table-name case via INFORMATION_SCHEMA so this works on both
-- case-sensitive (Linux, lower_case_table_names=0) and case-insensitive (Windows/Azure) MySQL.
--
-- Prefer a quiet time: the column change rebuilds the table.

SELECT 'Migration v2.37.0 - widen AGENTHISTORY.AGENCY_ID to BIGINT' AS status;

-- STEP 1: detect the table and the column as stored
SET @ah_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'AGENTHISTORY' LIMIT 1
);
SET @ag_col = (
    SELECT COLUMN_NAME FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @ah_table AND UPPER(COLUMN_NAME) = 'AGENCY_ID' LIMIT 1
);
SET @ag_type = (
    SELECT DATA_TYPE FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @ah_table AND COLUMN_NAME = @ag_col LIMIT 1
);
SET @ag_null = (
    SELECT IF(IS_NULLABLE = 'YES', 'NULL', 'NOT NULL') FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @ah_table AND COLUMN_NAME = @ag_col LIMIT 1
);

SELECT CONCAT('AGENTHISTORY: ', COALESCE(@ah_table, 'NOT FOUND'),
              ', AGENCY_ID: ', COALESCE(@ag_col, 'NOT FOUND'),
              ', type: ', COALESCE(@ag_type, 'n/a')) AS info;

-- STEP 2: report other *_ID columns of the table that are not BIGINT (report only, no change)
SELECT COLUMN_NAME AS other_non_bigint_id_column, COLUMN_TYPE AS column_type
FROM INFORMATION_SCHEMA.COLUMNS
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @ah_table
  AND UPPER(COLUMN_NAME) LIKE '%\_ID' AND UPPER(COLUMN_NAME) <> 'AGENCY_ID' AND DATA_TYPE <> 'bigint';

-- STEP 3: find a foreign key on AGENCY_ID (its name, parent and rules) so it can be re-created
SET @fk_name = (
    SELECT CONSTRAINT_NAME FROM INFORMATION_SCHEMA.KEY_COLUMN_USAGE
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @ah_table AND COLUMN_NAME = @ag_col
      AND REFERENCED_TABLE_NAME IS NOT NULL LIMIT 1
);
SET @fk_ref_table = (
    SELECT REFERENCED_TABLE_NAME FROM INFORMATION_SCHEMA.KEY_COLUMN_USAGE
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @ah_table AND COLUMN_NAME = @ag_col
      AND REFERENCED_TABLE_NAME IS NOT NULL LIMIT 1
);
SET @fk_ref_col = (
    SELECT REFERENCED_COLUMN_NAME FROM INFORMATION_SCHEMA.KEY_COLUMN_USAGE
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @ah_table AND COLUMN_NAME = @ag_col
      AND REFERENCED_TABLE_NAME IS NOT NULL LIMIT 1
);
SET @fk_upd = (
    SELECT UPDATE_RULE FROM INFORMATION_SCHEMA.REFERENTIAL_CONSTRAINTS
    WHERE CONSTRAINT_SCHEMA = DATABASE() AND TABLE_NAME = @ah_table AND CONSTRAINT_NAME = @fk_name LIMIT 1
);
SET @fk_del = (
    SELECT DELETE_RULE FROM INFORMATION_SCHEMA.REFERENTIAL_CONSTRAINTS
    WHERE CONSTRAINT_SCHEMA = DATABASE() AND TABLE_NAME = @ah_table AND CONSTRAINT_NAME = @fk_name LIMIT 1
);

-- The parent column type of that foreign key (a foreign key needs the same type on both sides)
SET @fk_ref_schema = (
    SELECT REFERENCED_TABLE_SCHEMA FROM INFORMATION_SCHEMA.KEY_COLUMN_USAGE
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @ah_table AND COLUMN_NAME = @ag_col
      AND REFERENCED_TABLE_NAME IS NOT NULL LIMIT 1
);
SET @fk_ref_type = (
    SELECT DATA_TYPE FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = @fk_ref_schema AND TABLE_NAME = @fk_ref_table AND COLUMN_NAME = @fk_ref_col LIMIT 1
);

-- Work to do only when the table and column exist and the type is not bigint
SET @needs_change = IF(@ah_table IS NOT NULL AND @ag_col IS NOT NULL AND @ag_type <> 'bigint', 1, 0);

-- If a foreign key exists and its parent column is not bigint, the foreign key could not be added
-- again after the widen. In that case change nothing (no drop, no widen) and report it.
SET @fk_blocked = IF(@needs_change = 1 AND @fk_name IS NOT NULL AND COALESCE(@fk_ref_type, 'unknown') <> 'bigint', 1, 0);
SET @needs_change = IF(@fk_blocked = 1, 0, @needs_change);
SET @blocked_msg = CONCAT('SELECT "SKIPPED: FK parent column is ', COALESCE(@fk_ref_type, 'unknown'),
                          ', widen by hand" AS status');

-- STEP 4: drop the foreign key on AGENCY_ID, only when the type must change and the parent column is bigint
SET @sql = IF(@needs_change = 1 AND @fk_name IS NOT NULL,
    CONCAT('ALTER TABLE ', @ah_table, ' DROP FOREIGN KEY ', @fk_name),
    IF(@fk_blocked = 1, @blocked_msg, 'SELECT "SKIPPED: no foreign key to drop" AS status')
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- STEP 5: widen the column (row values, NULL setting and indexes stay)
SET @sql = IF(@ah_table IS NULL,
    'SELECT "SKIPPED: AGENTHISTORY table not found" AS status',
    IF(@ag_col IS NULL,
        'SELECT "SKIPPED: AGENCY_ID column not found" AS status',
        IF(@fk_blocked = 1,
            @blocked_msg,
        IF(@needs_change = 0,
            'SELECT "SKIPPED: AGENCY_ID is already BIGINT" AS status',
            CONCAT('ALTER TABLE ', @ah_table, ' MODIFY COLUMN ', @ag_col, ' BIGINT ', @ag_null)
        ))
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- STEP 6: add the foreign key again, only when step 4 dropped one
SET @sql = IF(@needs_change = 1 AND @fk_name IS NOT NULL,
    CONCAT('ALTER TABLE ', @ah_table, ' ADD CONSTRAINT ', @fk_name, ' FOREIGN KEY (', @ag_col,
           ') REFERENCES ', @fk_ref_table, ' (', @fk_ref_col, ') ON DELETE ', @fk_del, ' ON UPDATE ', @fk_upd),
    'SELECT "SKIPPED: no foreign key to re-create" AS status'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Migration v2.37.0 complete' AS status;
