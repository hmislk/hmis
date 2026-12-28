-- Rollback v2.49.0: No automatic rollback.
-- The column may hold links of doctor reminder SMS to sessions. Drop it by hand only after checking.

SELECT 'Rollback v2.49.0 - nothing changed (no automatic rollback)' AS status;
