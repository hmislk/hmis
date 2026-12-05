-- Migration v2.1.5: Add Composite Indexes for PAYMENT_SCHEME_DISCOUNT Performance Optimization
-- Description: Optimize discount calculation queries to reduce item selection delay from 552ms to 2-5ms
-- Author: Dr M H B Ariyaratne
-- Date: 2025-12-13
-- GitHub Issue: #16990
-- Branch: 16990-speed-up-the-pharmacy-retail-sale
--
-- The table name is resolved from INFORMATION_SCHEMA at run time, so this one script works
-- with any lower_case_table_names setting (migration-dev.sql is not run by the migration page).
-- Each statement is on its own line ending with ';'. Each index is created only when it is missing,
-- so the script is safe to run again.

-- ==========================================
-- PRE-MIGRATION VERIFICATION
-- ==========================================

-- Step 1: Verify table existence
SELECT COUNT(*) AS table_count
FROM INFORMATION_SCHEMA.TABLES
WHERE TABLE_NAME IN ('PRICEMATRIX', 'pricematrix');

-- Step 2: Check current indexes
SELECT INDEX_NAME, COLUMN_NAME
FROM INFORMATION_SCHEMA.STATISTICS
WHERE TABLE_NAME IN ('PRICEMATRIX', 'pricematrix')
ORDER BY INDEX_NAME, SEQ_IN_INDEX;

-- ==========================================
-- INDEX CREATION - ITEM LEVEL DISCOUNTS
-- ==========================================

-- Resolve the real table name (SELECT output is ignored by the runner, only SET and DDL matter)
SET @pm_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'PRICEMATRIX'
    LIMIT 1
);

-- Step 3: item-level discount queries
SET @has_idx = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @pm_table AND INDEX_NAME = 'idx_psd_item'
);
-- If the table is missing, the CREATE INDEX names a missing table and fails, so the version stays pending.
SET @sql = IF(@pm_table IS NULL,
    'CREATE INDEX idx_psd_item ON PRICEMATRIX(RETIRED, PAYMENTMETHOD, ITEM_ID, PAYMENTSCHEME_ID, MEMBERSHIPSCHEME_ID)',
    IF(@has_idx > 0,
        'SELECT ''SKIPPED: idx_psd_item already exists'' AS status',
        CONCAT('CREATE INDEX idx_psd_item ON ', @pm_table, '(RETIRED, PAYMENTMETHOD, ITEM_ID, PAYMENTSCHEME_ID, MEMBERSHIPSCHEME_ID)')));
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 4: category-level discount queries
SET @has_idx = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @pm_table AND INDEX_NAME = 'idx_psd_category'
);
-- If the table is missing, the CREATE INDEX names a missing table and fails, so the version stays pending.
SET @sql = IF(@pm_table IS NULL,
    'CREATE INDEX idx_psd_category ON PRICEMATRIX(RETIRED, PAYMENTMETHOD, CATEGORY_ID, PAYMENTSCHEME_ID, MEMBERSHIPSCHEME_ID)',
    IF(@has_idx > 0,
        'SELECT ''SKIPPED: idx_psd_category already exists'' AS status',
        CONCAT('CREATE INDEX idx_psd_category ON ', @pm_table, '(RETIRED, PAYMENTMETHOD, CATEGORY_ID, PAYMENTSCHEME_ID, MEMBERSHIPSCHEME_ID)')));
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 5: department-level discount queries
SET @has_idx = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @pm_table AND INDEX_NAME = 'idx_psd_department'
);
-- If the table is missing, the CREATE INDEX names a missing table and fails, so the version stays pending.
SET @sql = IF(@pm_table IS NULL,
    'CREATE INDEX idx_psd_department ON PRICEMATRIX(RETIRED, PAYMENTMETHOD, DEPARTMENT_ID, PAYMENTSCHEME_ID, MEMBERSHIPSCHEME_ID)',
    IF(@has_idx > 0,
        'SELECT ''SKIPPED: idx_psd_department already exists'' AS status',
        CONCAT('CREATE INDEX idx_psd_department ON ', @pm_table, '(RETIRED, PAYMENTMETHOD, DEPARTMENT_ID, PAYMENTSCHEME_ID, MEMBERSHIPSCHEME_ID)')));
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ==========================================
-- POST-MIGRATION VERIFICATION
-- ==========================================

-- Step 9: Verify all indexes were created successfully
SELECT TABLE_NAME, INDEX_NAME, COLUMN_NAME, SEQ_IN_INDEX, CARDINALITY
FROM INFORMATION_SCHEMA.STATISTICS
WHERE INDEX_NAME LIKE 'idx_psd_%'
ORDER BY TABLE_NAME, INDEX_NAME, SEQ_IN_INDEX;

-- ==========================================
-- QUERY PLAN VERIFICATION (EXPLAIN)
-- ==========================================

-- Manual checks (kept as comments: the table name case differs between servers).
-- Test 1: Item-level discount query
-- EXPLAIN SELECT DISCOUNTPERCENT
-- FROM pricematrix
-- WHERE RETIRED=0
--   AND PAYMENTMETHOD='Cash'
--   AND PAYMENTSCHEME_ID IS NULL
--   AND MEMBERSHIPSCHEME_ID IS NULL
--   AND ITEM_ID=1

-- Test 2: Category-level discount query
-- EXPLAIN SELECT DISCOUNTPERCENT
-- FROM pricematrix
-- WHERE RETIRED=0
--   AND PAYMENTMETHOD='Cash'
--   AND PAYMENTSCHEME_ID IS NULL
--   AND MEMBERSHIPSCHEME_ID IS NULL
--   AND CATEGORY_ID=1

-- Test 3: Department-level discount query
-- EXPLAIN SELECT DISCOUNTPERCENT
-- FROM pricematrix
-- WHERE RETIRED=0
--   AND PAYMENTMETHOD='Cash'
--   AND PAYMENTSCHEME_ID IS NULL
--   AND MEMBERSHIPSCHEME_ID IS NULL
--   AND DEPARTMENT_ID=1

-- ==========================================
-- MIGRATION COMPLETE
-- ==========================================
-- Expected outcome:
-- - Query time reduction: 552ms → 2-5ms (100x faster)
-- - Item selection delay eliminated
-- - Discount hierarchy queries optimized (Item → Category → Department)
-- - No data changes, only schema optimization
-- - Application remains fully functional
-- ==========================================
