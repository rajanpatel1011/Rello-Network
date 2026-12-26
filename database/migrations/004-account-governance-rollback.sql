-- Reverts 004-account-governance.sql. DESTRUCTIVE: drops all governance data
-- (account status, role assignments, decisions, appointments, audit events).
-- Export those first if Phase B or later has written to them.
-- Legacy members.acc_type and the moderator table are untouched by both scripts.
-- Deploy the previous application version before running this.

DROP TABLE IF EXISTS governance_audit_events;
DROP TABLE IF EXISTS moderator_appointment_requests;
DROP TABLE IF EXISTS member_review_decisions;
DROP TABLE IF EXISTS moderator_role_assignments;

SET @ddl := IF((SELECT COUNT(*) FROM information_schema.table_constraints
                WHERE table_schema = DATABASE() AND table_name = 'members'
                  AND constraint_name = 'chk_members_account_status') > 0,
               'ALTER TABLE members DROP CONSTRAINT chk_members_account_status',
               'DO 0');
PREPARE governance_ddl FROM @ddl;
EXECUTE governance_ddl;
DEALLOCATE PREPARE governance_ddl;

SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'members'
                  AND column_name = 'account_status') > 0,
               'ALTER TABLE members DROP COLUMN account_status',
               'DO 0');
PREPARE governance_ddl FROM @ddl;
EXECUTE governance_ddl;
DEALLOCATE PREPARE governance_ddl;
