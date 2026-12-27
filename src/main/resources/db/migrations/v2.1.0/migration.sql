-- Migration Script v2.1.0: Add consumption_allowed field to Item table
-- Purpose: Add consumptionAllowed attribute with proper defaults and constraints
-- Date: 2025-11-09
-- Issue: https://github.com/hmislk/hmis/issues/16415

-- Table name is resolved at run time, so the script works with any lower_case_table_names setting.
-- Each statement is on its own line ending with ';' (the runner splits at a ';' at the end of a line).
-- The script is safe to run again: the column is added only when it does not exist.

SET @item_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ITEM'
    LIMIT 1
);

SET @has_col = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @item_table
      AND UPPER(COLUMN_NAME) = 'CONSUMPTION_ALLOWED'
);

-- Step 1: Add the consumption_allowed column (nullable initially)
-- This allows existing rows to be updated before adding NOT NULL constraint
-- If the ITEM table is missing, the ALTER names a missing table and fails, so the version stays pending.
SET @sql = IF(@item_table IS NULL,
    'ALTER TABLE ITEM ADD COLUMN consumption_allowed BOOLEAN',
    IF(@has_col > 0,
        'SELECT ''SKIPPED: consumption_allowed already exists'' AS status',
        CONCAT('ALTER TABLE ', @item_table, ' ADD COLUMN consumption_allowed BOOLEAN')));
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 2: Backfill existing records with TRUE (default allowed behavior)
-- This ensures all legacy items remain available for consumption
SET @sql = CONCAT('UPDATE ', @item_table, ' SET consumption_allowed = TRUE WHERE consumption_allowed IS NULL');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 3: Add NOT NULL constraint with default value
-- This prevents future NULL values and sets default for new records
SET @sql = CONCAT('ALTER TABLE ', @item_table, ' MODIFY COLUMN consumption_allowed BOOLEAN NOT NULL DEFAULT TRUE');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 4: Verification queries (these are comments for manual verification)
-- Verify all rows have non-null values:
-- SELECT COUNT(*) as total_items,
--        SUM(CASE WHEN consumption_allowed IS NULL THEN 1 ELSE 0 END) as null_count,
--        SUM(CASE WHEN consumption_allowed = TRUE THEN 1 ELSE 0 END) as allowed_count,
--        SUM(CASE WHEN consumption_allowed = FALSE THEN 1 ELSE 0 END) as blocked_count
-- FROM item;

-- Verify column constraints:
-- DESCRIBE item;
-- or
-- SHOW COLUMNS FROM item LIKE 'consumption_allowed';

-- Migration Success Criteria:
-- 1. All existing items have consumption_allowed = TRUE
-- 2. Column is NOT NULL with DEFAULT TRUE
-- 3. No NULL values exist in the table
-- 4. New items will automatically get consumption_allowed = TRUE