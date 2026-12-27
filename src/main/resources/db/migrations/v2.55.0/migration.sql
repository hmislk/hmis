-- Migration v2.55.0: raw analyzer messages (ANALYZERMESSAGE table, issue 27236)
--
-- The entity AnalyzerMessage gets new fields and is used for the first time. Production has no DDL
-- generation, so run this BEFORE deploying a build that maps the new fields.
-- Safe to re-run:
--   * the table is created only when it is missing (in the old form: ID and the six old columns);
--   * each missing column and each missing index is added one by one;
--   * MESSAGE is changed to LONGTEXT utf8mb4 only when it is not that already;
--   * no data is changed, with one exception: a row with no RECEIVEDAT (it was there before the column,
--     for example after a rollback) gets the time of this run, so that the clean-up job finds it later.
--     A run that stopped after the column was added is completed by the next run.
--
-- UNIVERSAL: detects the actual table-name case via INFORMATION_SCHEMA so this works on both
-- case-sensitive (Linux, lower_case_table_names=0) and case-insensitive (Windows/Azure) MySQL.
-- A new table is created in the same case as the existing WEBUSER table (HEX makes the
-- comparison case-sensitive with every collation). An old table keeps the case that it has.
-- No foreign keys, like the other hand-made tables.
-- utf8mb4: a message can have a Greek letter, and some databases have latin1 as default.

SELECT 'Migration v2.55.0 - raw analyzer messages' AS status;

SET @webuser_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'WEBUSER' LIMIT 1
);

-- Step 1: create ANALYZERMESSAGE (old form) when it is missing
SET @new_table = IF(HEX(@webuser_table) = HEX(UPPER(@webuser_table)), 'ANALYZERMESSAGE', 'analyzermessage');
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE'
);
SET @sql = IF(@webuser_table IS NULL,
    'SELECT "SKIPPED: WEBUSER table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: ANALYZERMESSAGE already exists" AS status',
        CONCAT('CREATE TABLE ', @new_table, ' (',
            'ID BIGINT NOT NULL AUTO_INCREMENT, ',
            'MESSAGETYPE VARCHAR(255) DEFAULT NULL, ',
            'MESSAGEID VARCHAR(255) DEFAULT NULL, ',
            'MESSAGE LONGTEXT DEFAULT NULL, ',
            'WEBUSER_ID BIGINT DEFAULT NULL, ',
            'DEPARTMENT_ID BIGINT DEFAULT NULL, ',
            'PRIMARY KEY (ID)) DEFAULT CHARSET=utf8mb4')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- The table as it is now (new or old), with its own case
SET @am_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' LIMIT 1
);

-- Step 1b: the ID column must be AUTO_INCREMENT (an old table made by hand can lack it).
-- It is repaired when ID is the primary key. Otherwise the script FAILS here, so that the migration is not
-- marked as done: fix the table by hand (make ID the primary key with AUTO_INCREMENT), then run this script again.
-- The failure is a SELECT from a table that does not exist: its name is the message (at most 64 characters).
SET @id_extra = (
    SELECT EXTRA FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(COLUMN_NAME) = 'ID' LIMIT 1
);
SET @id_key = (
    SELECT COLUMN_KEY FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(COLUMN_NAME) = 'ID' LIMIT 1
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@id_key IS NULL,
        'SELECT * FROM `STOP: ANALYZERMESSAGE has no ID column`',
        IF(LOWER(@id_extra) LIKE '%auto_increment%',
            'SELECT "SKIPPED: column ID is already AUTO_INCREMENT" AS status',
            IF(@id_key = 'PRI',
                CONCAT('ALTER TABLE ', @am_table, ' MODIFY COLUMN ID BIGINT NOT NULL AUTO_INCREMENT'),
                'SELECT * FROM `STOP: column ID of ANALYZERMESSAGE is not the primary key`'
            )
        )
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 2: column RECEIVEDAT
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(COLUMN_NAME) = 'RECEIVEDAT'
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: column RECEIVEDAT already exists" AS status',
        CONCAT('ALTER TABLE ', @am_table, ' ADD COLUMN RECEIVEDAT DATETIME DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 2b: rows with no received time (see the top of this file)
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    CONCAT('UPDATE ', @am_table, ' SET RECEIVEDAT = NOW() WHERE RECEIVEDAT IS NULL')
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 3: column ENDPOINT
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(COLUMN_NAME) = 'ENDPOINT'
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: column ENDPOINT already exists" AS status',
        CONCAT('ALTER TABLE ', @am_table, ' ADD COLUMN ENDPOINT VARCHAR(255) DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 4: column DEPARTMENTMACHINE_ID
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(COLUMN_NAME) = 'DEPARTMENTMACHINE_ID'
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: column DEPARTMENTMACHINE_ID already exists" AS status',
        CONCAT('ALTER TABLE ', @am_table, ' ADD COLUMN DEPARTMENTMACHINE_ID BIGINT DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 5: column MACHINE_ID
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(COLUMN_NAME) = 'MACHINE_ID'
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: column MACHINE_ID already exists" AS status',
        CONCAT('ALTER TABLE ', @am_table, ' ADD COLUMN MACHINE_ID BIGINT DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 6: column ANALYZERTEXT
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(COLUMN_NAME) = 'ANALYZERTEXT'
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: column ANALYZERTEXT already exists" AS status',
        CONCAT('ALTER TABLE ', @am_table, ' ADD COLUMN ANALYZERTEXT VARCHAR(255) DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 7: column IPADDRESS
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(COLUMN_NAME) = 'IPADDRESS'
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: column IPADDRESS already exists" AS status',
        CONCAT('ALTER TABLE ', @am_table, ' ADD COLUMN IPADDRESS VARCHAR(255) DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 8: column CONTENTHASH
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(COLUMN_NAME) = 'CONTENTHASH'
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: column CONTENTHASH already exists" AS status',
        CONCAT('ALTER TABLE ', @am_table, ' ADD COLUMN CONTENTHASH VARCHAR(64) DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 9: column STATUS
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(COLUMN_NAME) = 'STATUS'
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: column STATUS already exists" AS status',
        CONCAT('ALTER TABLE ', @am_table, ' ADD COLUMN STATUS VARCHAR(255) DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 10: column ERRORTEXT
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(COLUMN_NAME) = 'ERRORTEXT'
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: column ERRORTEXT already exists" AS status',
        CONCAT('ALTER TABLE ', @am_table, ' ADD COLUMN ERRORTEXT VARCHAR(1000) DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 11: column RESULTCOUNT
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(COLUMN_NAME) = 'RESULTCOUNT'
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: column RESULTCOUNT already exists" AS status',
        CONCAT('ALTER TABLE ', @am_table, ' ADD COLUMN RESULTCOUNT INT DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 12: column SAVEDCOUNT
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(COLUMN_NAME) = 'SAVEDCOUNT'
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: column SAVEDCOUNT already exists" AS status',
        CONCAT('ALTER TABLE ', @am_table, ' ADD COLUMN SAVEDCOUNT INT DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 13: column TRUSTEDTIME
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(COLUMN_NAME) = 'TRUSTEDTIME'
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: column TRUSTEDTIME already exists" AS status',
        CONCAT('ALTER TABLE ', @am_table, ' ADD COLUMN TRUSTEDTIME TINYINT(1) NOT NULL DEFAULT 0')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 14: column DUPLICATEOF_ID
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(COLUMN_NAME) = 'DUPLICATEOF_ID'
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: column DUPLICATEOF_ID already exists" AS status',
        CONCAT('ALTER TABLE ', @am_table, ' ADD COLUMN DUPLICATEOF_ID BIGINT DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 15: column BODYCLEAREDAT
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(COLUMN_NAME) = 'BODYCLEAREDAT'
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: column BODYCLEAREDAT already exists" AS status',
        CONCAT('ALTER TABLE ', @am_table, ' ADD COLUMN BODYCLEAREDAT DATETIME DEFAULT NULL')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 16: MESSAGE must be LONGTEXT utf8mb4 (add it when it is missing)
SET @msg_type = (
    SELECT CONCAT(DATA_TYPE, '/', IFNULL(CHARACTER_SET_NAME, ''))
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(COLUMN_NAME) = 'MESSAGE' LIMIT 1
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@msg_type IS NULL,
        CONCAT('ALTER TABLE ', @am_table, ' ADD COLUMN MESSAGE LONGTEXT CHARACTER SET utf8mb4 DEFAULT NULL'),
        IF(@msg_type = 'longtext/utf8mb4',
            'SELECT "SKIPPED: column MESSAGE is already LONGTEXT utf8mb4" AS status',
            CONCAT('ALTER TABLE ', @am_table, ' MODIFY COLUMN MESSAGE LONGTEXT CHARACTER SET utf8mb4 DEFAULT NULL')
        )
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 17: index IDX_ANALYZERMESSAGE_HASH
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(INDEX_NAME) = 'IDX_ANALYZERMESSAGE_HASH'
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: index IDX_ANALYZERMESSAGE_HASH already exists" AS status',
        CONCAT('ALTER TABLE ', @am_table, ' ADD INDEX IDX_ANALYZERMESSAGE_HASH (CONTENTHASH)')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 18: index IDX_ANALYZERMESSAGE_MACHINE_RECEIVED
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(INDEX_NAME) = 'IDX_ANALYZERMESSAGE_MACHINE_RECEIVED'
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: index IDX_ANALYZERMESSAGE_MACHINE_RECEIVED already exists" AS status',
        CONCAT('ALTER TABLE ', @am_table, ' ADD INDEX IDX_ANALYZERMESSAGE_MACHINE_RECEIVED (DEPARTMENTMACHINE_ID, RECEIVEDAT)')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 19: index IDX_ANALYZERMESSAGE_RECEIVED
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(INDEX_NAME) = 'IDX_ANALYZERMESSAGE_RECEIVED'
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: index IDX_ANALYZERMESSAGE_RECEIVED already exists" AS status',
        CONCAT('ALTER TABLE ', @am_table, ' ADD INDEX IDX_ANALYZERMESSAGE_RECEIVED (RECEIVEDAT)')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Step 19: index IDX_ANALYZERMESSAGE_CLEAR (for the nightly clear of old texts)
SET @exists = (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'ANALYZERMESSAGE' AND UPPER(INDEX_NAME) = 'IDX_ANALYZERMESSAGE_CLEAR'
);
SET @sql = IF(@am_table IS NULL,
    'SELECT "SKIPPED: ANALYZERMESSAGE table not found" AS status',
    IF(@exists > 0,
        'SELECT "SKIPPED: index IDX_ANALYZERMESSAGE_CLEAR already exists" AS status',
        CONCAT('ALTER TABLE ', @am_table, ' ADD INDEX IDX_ANALYZERMESSAGE_CLEAR (BODYCLEAREDAT, RECEIVEDAT)')
    )
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Migration v2.55.0 complete' AS status;
