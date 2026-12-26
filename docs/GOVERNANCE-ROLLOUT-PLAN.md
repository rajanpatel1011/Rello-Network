# Three-Tier Account Governance Rollout Plan (Phase D)

This document defines the deployment, backup, verification, and rollback steps for rolling out Phases A–C of `docs/THREE-TIER-ACCOUNT-GOVERNANCE-SPEC.md`.

> **Safety rule:** Do **not** run any migration against production without an explicit backup, a rehearsal on a sanitized production copy, and written operator authorization.

## 1. Pre-deployment prerequisites

1. **Full database backup** (schema + data) verified restorable into a disposable instance.
2. **Rehearse migrations on a sanitized copy** of production data (MySQL 8 / MariaDB 10.x):
   - `database/migrations/004-account-governance.sql` (Phase A)
   - `database/migrations/005-phase-b-member-verification.sql` (Phase B)
3. **Reconcile legacy accounts before enforcing Phase C:**
   - Confirm every `members` row with `acc_type = 1` has an intended `moderator_role_assignments` row with `status = 'ACTIVE'` (flagged Phase A open item: e.g., sample member `5`).
   - Confirm `members` with unexpected `acc_type` values were mapped to `INACTIVE` intentionally.
   - Review any open `tempuserdata` rows (`email_verify = 0` vs `email_verify = 1`) and legacy `modrequest` rows.

## 2. Rollout order

1. Enable maintenance window / pause user traffic.
2. Back up the production database.
3. Apply `004-account-governance.sql`.
4. Apply `005-phase-b-member-verification.sql`.
5. Run reconciliation queries:
   - `SELECT account_status, COUNT(*) FROM members GROUP BY account_status;`
   - `SELECT status, COUNT(*) FROM moderator_role_assignments GROUP BY status;`
   - `SELECT application_status, COUNT(*) FROM tempuserdata GROUP BY application_status;`
6. Deploy the updated application build.
7. Run smoke checks:
   - Public `/` and `/login` load cleanly.
   - Unapproved applicant (`PENDING_MODERATOR_REVIEW`) cannot log in.
   - Active member can log in and browse `/members`, `/profile`, `/forum`.
   - Active moderator can open `/moderation/user-requests` and `/moderation/members`.
   - Revoking a moderator in `/admin/governance` removes `/moderation/**` access on the very next request while keeping member access.
   - Administrator login works at `/admin/login` and `/admin/governance` loads audit events.
8. Resume traffic and monitor application logs and `governance_audit_events`.

## 3. Rollback order

1. Stop the new application version.
2. Deploy the previous application version (compatible with `members.acc_type`).
3. If schema rollback is required:
   - Apply `database/migrations/005-phase-b-member-verification-rollback.sql`.
   - Apply `database/migrations/004-account-governance-rollback.sql`.
4. If data corruption occurred, restore from the pre-deployment backup.

## 4. Current verification status

- Embedded H2 automated suite: verified via `mvn test` (see `THREE-TIER-ACCOUNT-GOVERNANCE-SPEC.md` validation gates).
- Real MySQL 8 / MariaDB 10.x rehearsal of `005-phase-b-member-verification.sql` and sanitized production copy rehearsal remain **pending** before production cutover.
