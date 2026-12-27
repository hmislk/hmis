-- Rollback v2.52.0: No automatic rollback.
-- The column may hold claim times of queued SMS. Drop it by hand only after checking.

SELECT 'Rollback v2.52.0 - nothing changed (no automatic rollback)' AS status;
