-- Phase B: two-moderator member verification (docs/THREE-TIER-ACCOUNT-GOVERNANCE-SPEC.md).
-- MySQL 8 / MariaDB 10.x. Safe to run repeatedly. Back up the database first.
-- Requires 004-account-governance.sql to be applied first.
-- Rollback: 005-phase-b-member-verification-rollback.sql

-- 1. Explicit application status on tempuserdata so verified, rejected (INACTIVE),
--    and approved (ACTIVE) applications are distinguishable without erasing history.
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'tempuserdata'
                  AND column_name = 'application_status') = 0,
               'ALTER TABLE tempuserdata ADD COLUMN application_status VARCHAR(32) NULL',
               'DO 0');
PREPARE phase_b_ddl FROM @ddl;
EXECUTE phase_b_ddl;
DEALLOCATE PREPARE phase_b_ddl;

UPDATE tempuserdata
SET application_status = CASE
    WHEN email_verify = 1 THEN 'PENDING_MODERATOR_REVIEW'
    ELSE 'PENDING_EMAIL'
END
WHERE application_status IS NULL;

ALTER TABLE tempuserdata MODIFY COLUMN application_status VARCHAR(32) NOT NULL DEFAULT 'PENDING_EMAIL';

SET @ddl := IF((SELECT COUNT(*) FROM information_schema.table_constraints
                WHERE table_schema = DATABASE() AND table_name = 'tempuserdata'
                  AND constraint_name = 'chk_tempuserdata_application_status') = 0,
               'ALTER TABLE tempuserdata ADD CONSTRAINT chk_tempuserdata_application_status CHECK (application_status IN (''PENDING_EMAIL'', ''PENDING_MODERATOR_REVIEW'', ''ACTIVE'', ''INACTIVE''))',
               'DO 0');
PREPARE phase_b_ddl FROM @ddl;
EXECUTE phase_b_ddl;
DEALLOCATE PREPARE phase_b_ddl;
