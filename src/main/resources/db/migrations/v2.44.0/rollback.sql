-- Rollback v2.44.0: retire the flat rate ranges, then drop PAYMENTSCHEME.FLATRATE
-- Issue: #26591
-- ORDER: stop the application, run this script, then start the previous build. The previous build
-- does not know the ranges and must not serve billing requests while they are live.
-- WARNING: this retires the flat rate ranges and deletes the Flat Rate ticks saved on schemes.
-- Other discount rate rows are not changed. Safe to re-run.

SET @ps_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'PAYMENTSCHEME' LIMIT 1
);
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'PAYMENTSCHEME' AND UPPER(COLUMN_NAME) = 'FLATRATE'
);

-- Step 1: retire the ranges while the tick still shows which schemes they belong to. A range is a
-- discount rate row of a ticked scheme that has a payment method and no bill type or target.
SET @pm_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'PRICEMATRIX' LIMIT 1
);
SET @sql = IF(@ps_table IS NULL OR @pm_table IS NULL OR @exists = 0,
    'SELECT "SKIPPED: no flat rate ranges to retire" AS status',
    CONCAT('UPDATE ', @pm_table, ' pm JOIN ', @ps_table, ' ps ON ps.ID = pm.PAYMENTSCHEME_ID',
        ' SET pm.RETIRED = 1, pm.RETIREDAT = NOW(),',
        ' pm.RETIRECOMMENTS = ''Retired by the rollback of migration v2.44.0''',
        ' WHERE ps.FLATRATE = 1',
        ' AND pm.DTYPE = ''PaymentSchemeDiscount''',
        ' AND pm.RETIRED = 0',
        ' AND pm.PAYMENTMETHOD IS NOT NULL',
        ' AND pm.BILLTYPE IS NULL',
        ' AND pm.MEMBERSHIPSCHEME_ID IS NULL',
        ' AND pm.DEPARTMENT_ID IS NULL',
        ' AND pm.TOINSTITUTION_ID IS NULL',
        ' AND pm.INSTITUTION_ID IS NULL',
        ' AND pm.CREDITCOMPANY_ID IS NULL',
        ' AND pm.CATEGORY_ID IS NULL',
        ' AND pm.ITEM_ID IS NULL')
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 2: drop the column.
SET @sql = IF(@ps_table IS NULL OR @exists = 0,
    'SELECT "SKIPPED: column not found" AS status',
    CONCAT('ALTER TABLE ', @ps_table, ' DROP COLUMN FLATRATE')
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Rollback v2.44.0 complete' AS status;
