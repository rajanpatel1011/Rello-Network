-- Phase A: account and role model (docs/THREE-TIER-ACCOUNT-GOVERNANCE-SPEC.md).
-- MySQL 8 / MariaDB 10.x. Safe to run repeatedly. Back up the database first.
-- Run before deploying the application version that ships with this script.
-- Rollback: 004-account-governance-rollback.sql

-- 1. Account status. Added as nullable so that only unmapped rows are backfilled.
SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'members'
                  AND column_name = 'account_status') = 0,
               'ALTER TABLE members ADD COLUMN account_status VARCHAR(32) NULL',
               'DO 0');
PREPARE governance_ddl FROM @ddl;
EXECUTE governance_ddl;
DEALLOCATE PREPARE governance_ddl;

-- acc_type 0, 1 and NULL can log in today and stay ACTIVE.
-- Any other value is refused at login today and stays locked out as INACTIVE.
UPDATE members
SET account_status = CASE WHEN acc_type IS NULL OR acc_type IN (0, 1) THEN 'ACTIVE' ELSE 'INACTIVE' END
WHERE account_status IS NULL;

-- The ACTIVE default keeps the current account creation paths working until Phase B.
ALTER TABLE members MODIFY COLUMN account_status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE';

SET @ddl := IF((SELECT COUNT(*) FROM information_schema.table_constraints
                WHERE table_schema = DATABASE() AND table_name = 'members'
                  AND constraint_name = 'chk_members_account_status') = 0,
               'ALTER TABLE members ADD CONSTRAINT chk_members_account_status CHECK (account_status IN (''PENDING_EMAIL'', ''PENDING_MODERATOR_REVIEW'', ''ACTIVE'', ''INACTIVE'', ''REMOVED''))',
               'DO 0');
PREPARE governance_ddl FROM @ddl;
EXECUTE governance_ddl;
DEALLOCATE PREPARE governance_ddl;

-- 2. Moderator role assignment.
CREATE TABLE IF NOT EXISTS moderator_role_assignments (
  member_id INTEGER NOT NULL PRIMARY KEY,
  status VARCHAR(16) NOT NULL,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT chk_moderator_role_status CHECK (status IN ('ACTIVE', 'REVOKED'))
);

-- acc_type = 1 is what grants moderator access today. A row in the legacy
-- moderator table alone grants nothing, so it is not promoted here.
INSERT INTO moderator_role_assignments (member_id, status)
SELECT m.m_Id, 'ACTIVE' FROM members m
WHERE m.acc_type = 1
  AND NOT EXISTS (SELECT 1 FROM moderator_role_assignments a WHERE a.member_id = m.m_Id);

-- 3. Member review decisions: one per reviewer per application.
-- application_id is tempuserdata.tempUID; no foreign key, decisions outlive the application row.
CREATE TABLE IF NOT EXISTS member_review_decisions (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  application_id INTEGER NOT NULL,
  actor_type VARCHAR(16) NOT NULL,
  actor_id BIGINT NOT NULL,
  decision VARCHAR(16) NOT NULL,
  reason VARCHAR(500),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT uk_review_application_actor UNIQUE (application_id, actor_type, actor_id),
  CONSTRAINT chk_review_actor CHECK (actor_type IN ('MODERATOR', 'ADMINISTRATOR')),
  CONSTRAINT chk_review_decision CHECK (decision IN ('APPROVE', 'REJECT')),
  CONSTRAINT chk_review_override_reason CHECK (actor_type <> 'ADMINISTRATOR' OR reason IS NOT NULL)
);

-- 4. Moderator appointment requests: at most one pending request per member.
CREATE TABLE IF NOT EXISTS moderator_appointment_requests (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  member_id INTEGER NOT NULL,
  status VARCHAR(32) NOT NULL,
  requested_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  decided_by_admin_id BIGINT,
  decided_at TIMESTAMP NULL,
  reason VARCHAR(500),
  pending_member_id INTEGER GENERATED ALWAYS AS (CASE WHEN status = 'PENDING_ADMIN_REVIEW' THEN member_id END),
  CONSTRAINT uk_appointment_pending UNIQUE (pending_member_id),
  CONSTRAINT chk_appointment_status CHECK (status IN ('PENDING_ADMIN_REVIEW', 'APPROVED', 'REJECTED')),
  CONSTRAINT chk_appointment_decision CHECK (status = 'PENDING_ADMIN_REVIEW'
    OR (decided_by_admin_id IS NOT NULL AND decided_at IS NOT NULL AND reason IS NOT NULL)),
  INDEX idx_appointment_member (member_id, status)
);

-- 5. Audit events.
CREATE TABLE IF NOT EXISTS governance_audit_events (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  actor_type VARCHAR(16) NOT NULL,
  actor_id BIGINT,
  target_type VARCHAR(16) NOT NULL,
  target_id INTEGER NOT NULL,
  action VARCHAR(64) NOT NULL,
  prior_state VARCHAR(32),
  new_state VARCHAR(32),
  reason VARCHAR(500),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT chk_audit_actor CHECK (actor_type IN ('ADMINISTRATOR', 'MODERATOR', 'MEMBER', 'SYSTEM')),
  CONSTRAINT chk_audit_target CHECK (target_type IN ('MEMBER', 'APPLICATION')),
  INDEX idx_audit_target (target_type, target_id, created_at),
  INDEX idx_audit_actor (actor_type, actor_id)
);
