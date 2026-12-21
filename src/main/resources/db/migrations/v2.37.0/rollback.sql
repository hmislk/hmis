-- Rollback v2.37.0: none
-- There is no automatic rollback. Narrowing AGENTHISTORY.AGENCY_ID back to SMALLINT can fail or
-- cut data: any Institution id above 32767 does not fit, and the column holds those ids after
-- the migration. A BIGINT column is also what the Institution id needs. Leave the column as it is.
-- If a manual change is ever needed, restore from the backup taken before the migration.

SELECT 'Rollback v2.37.0 - no automatic rollback: AGENTHISTORY.AGENCY_ID stays BIGINT' AS status;
