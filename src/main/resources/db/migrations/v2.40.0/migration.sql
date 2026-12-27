-- Migration v2.40.0: CLIENTACCOUNT approval columns for remote client portal registration
-- Issue: #25849
--
-- ClientAccount maps the four columns below (approval status, who approved, when, and the
-- reason shown when a registration is rejected). The portal login reads this table, so add
-- the columns BEFORE deploying the build that maps them.
--
-- Safe to re-run: each column is added only when missing. Existing accounts are set to
-- APPROVED, so no existing portal account changes behaviour.
--
-- UNIVERSAL: detects the actual table-name case via INFORMATION_SCHEMA (Linux and Windows MySQL).

SELECT 'Migration v2.40.0 - CLIENTACCOUNT approval columns' AS status;

SET @ca_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'CLIENTACCOUNT' LIMIT 1
);

-- STEP 1: APPROVALSTATUS
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'CLIENTACCOUNT' AND UPPER(COLUMN_NAME) = 'APPROVALSTATUS'
);
SET @sql = IF(@ca_table IS NULL,
    'SELECT "SKIPPED: CLIENTACCOUNT table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: APPROVALSTATUS already exists" AS status',
        CONCAT('ALTER TABLE ', @ca_table, ' ADD COLUMN APPROVALSTATUS VARCHAR(255) DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- STEP 2: APPROVEDBY_ID
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'CLIENTACCOUNT' AND UPPER(COLUMN_NAME) = 'APPROVEDBY_ID'
);
SET @sql = IF(@ca_table IS NULL,
    'SELECT "SKIPPED: CLIENTACCOUNT table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: APPROVEDBY_ID already exists" AS status',
        CONCAT('ALTER TABLE ', @ca_table, ' ADD COLUMN APPROVEDBY_ID BIGINT DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- STEP 3: APPROVEDAT
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'CLIENTACCOUNT' AND UPPER(COLUMN_NAME) = 'APPROVEDAT'
);
SET @sql = IF(@ca_table IS NULL,
    'SELECT "SKIPPED: CLIENTACCOUNT table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: APPROVEDAT already exists" AS status',
        CONCAT('ALTER TABLE ', @ca_table, ' ADD COLUMN APPROVEDAT DATETIME DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- STEP 4: APPROVALCOMMENTS
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'CLIENTACCOUNT' AND UPPER(COLUMN_NAME) = 'APPROVALCOMMENTS'
);
SET @sql = IF(@ca_table IS NULL,
    'SELECT "SKIPPED: CLIENTACCOUNT table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: APPROVALCOMMENTS already exists" AS status',
        CONCAT('ALTER TABLE ', @ca_table, ' ADD COLUMN APPROVALCOMMENTS VARCHAR(255) DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- STEP 5: existing accounts were made before approvals existed; mark them approved
SET @sql = IF(@ca_table IS NULL,
    'SELECT "SKIPPED: CLIENTACCOUNT table not found" AS status',
    CONCAT('UPDATE ', @ca_table, ' SET APPROVALSTATUS = ''APPROVED'', APPROVALCOMMENTS = ''Existing account'' WHERE APPROVALSTATUS IS NULL')
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Migration v2.40.0 complete' AS status;
