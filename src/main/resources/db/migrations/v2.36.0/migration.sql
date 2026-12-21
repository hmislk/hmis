-- Migration v2.36.0: channel agent credit uses one field (INSTITUTION.ALLOWEDCREDITLIMIT)
--
-- Channel booking now reads and writes ALLOWEDCREDITLIMIT for agents. Some agents have a value only in
-- ALLOWEDCREDIT (set on the old credit-limit update page). Copy it across, for agents only.
--
-- Rows where ALLOWEDCREDITLIMIT already has a value are not touched. Collecting centres and other
-- institution types are not touched. Safe to re-run: after the first run no row matches.
--
-- UNIVERSAL: detects actual table-name case via INFORMATION_SCHEMA.

SELECT 'Migration v2.36.0 - agent credit limit field' AS status;

SET @inst_table = (
    SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND UPPER(TABLE_NAME) = 'INSTITUTION' LIMIT 1
);

SELECT CONCAT('INSTITUTION: ', COALESCE(@inst_table, 'NOT FOUND')) AS info;

SET @sql = IF(@inst_table IS NULL,
    'SELECT "SKIPPED: INSTITUTION table not found" AS status',
    CONCAT('UPDATE ', @inst_table,
           ' SET ALLOWEDCREDITLIMIT = ALLOWEDCREDIT',
           ' WHERE INSTITUTIONTYPE = ''Agency''',
           ' AND (ALLOWEDCREDITLIMIT IS NULL OR ALLOWEDCREDITLIMIT = 0)',
           ' AND ALLOWEDCREDIT > 0')
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SELECT 'Migration v2.36.0 complete' AS status;
