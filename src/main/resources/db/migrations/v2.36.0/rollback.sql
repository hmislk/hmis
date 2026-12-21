-- Rollback v2.36.0: no automatic rollback.
-- The migration copies values into ALLOWEDCREDITLIMIT and keeps no record of which rows it changed.
-- ALLOWEDCREDIT is not changed, so the old value is still there. Restore from backup if needed.
SELECT 'v2.36.0 has no data rollback' AS status;
