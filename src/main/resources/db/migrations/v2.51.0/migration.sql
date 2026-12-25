-- Migration v2.51.0: record analyzer events by department analyzer
--
-- Adds ANALYZEREVENT.DEPARTMENTANALYZER_ID (the DepartmentMachine of the event) and an
-- index on (DEPARTMENTANALYZER_ID, EVENTAT). Then links each existing event that has no
-- department analyzer to the one active DEPARTMENTMACHINE with the same department and
-- analyzer. Events with no match, or more than one match, stay unlinked.
-- Safe to re-run: the column and index are added only when missing, and only unlinked
-- events are updated.
--
-- UNIVERSAL: detects actual table-name case via INFORMATION_SCHEMA so this works on both
-- case-sensitive (Linux, lower_case_table_names=0) and case-insensitive (Windows/Azure) MySQL.

SELECT 'Migration v2.51.0 - ANALYZEREVENT.DEPARTMENTANALYZER_ID' AS status;

SET @ae_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZEREVENT' LIMIT 1
);
SET @dm_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'DEPARTMENTMACHINE' LIMIT 1
);

-- Step 1: column
SET @col_exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @ae_table
      AND UPPER(COLUMN_NAME) = 'DEPARTMENTANALYZER_ID'
);
SET @sql = IF(@ae_table IS NULL,
    'SELECT "SKIPPED: ANALYZEREVENT table not found. Run v2.50.0 first." AS status',
    IF(@col_exists > 0,
        'SELECT "SKIPPED: DEPARTMENTANALYZER_ID already exists" AS status',
        CONCAT('ALTER TABLE ', @ae_table, ' ADD COLUMN DEPARTMENTANALYZER_ID BIGINT DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 2: index
SET @idx_exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @ae_table
      AND INDEX_NAME = 'IDX_ANALYZEREVENT_DEPTANALYZER_EVENTAT'
);
SET @sql = IF(@ae_table IS NULL,
    'SELECT "SKIPPED: ANALYZEREVENT table not found" AS status',
    IF(@idx_exists > 0,
        'SELECT "SKIPPED: IDX_ANALYZEREVENT_DEPTANALYZER_EVENTAT already exists" AS status',
        CONCAT('CREATE INDEX IDX_ANALYZEREVENT_DEPTANALYZER_EVENTAT ON ', @ae_table, ' (DEPARTMENTANALYZER_ID, EVENTAT)')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 3: link existing events to their only active department analyzer
SET @sql = IF(@ae_table IS NULL OR @dm_table IS NULL,
    'SELECT "SKIPPED: ANALYZEREVENT or DEPARTMENTMACHINE table not found" AS status',
    CONCAT('UPDATE ', @ae_table, ' e ',
        'JOIN (SELECT DEPARTMENT_ID, MACHINE_ID, MIN(ID) AS DM_ID FROM ', @dm_table, ' ',
        '      WHERE RETIRED = 0 AND DEPARTMENT_ID IS NOT NULL AND MACHINE_ID IS NOT NULL ',
        '      GROUP BY DEPARTMENT_ID, MACHINE_ID HAVING COUNT(*) = 1) dm ',
        '  ON dm.DEPARTMENT_ID = e.DEPARTMENT_ID AND dm.MACHINE_ID = e.ANALYZER_ID ',
        'SET e.DEPARTMENTANALYZER_ID = dm.DM_ID ',
        'WHERE e.DEPARTMENTANALYZER_ID IS NULL')
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Migration v2.51.0 complete' AS status;
