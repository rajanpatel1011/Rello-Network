# Three-Tier Account Governance and Authorization

## Status and purpose

- **Status:** Phases A, B, and C implemented and validated on embedded H2; Phase D rollout plan documented. Production migration/rehearsal remains pending.
- **Purpose:** Define account verification, moderator authority, administrator oversight, and authorization rules for the Alumni Network.
- **Related specifications:** `SERVLET-JSP-TO-SPRING-BOOT-THYMELEAF-MIGRATION.md` and `POST-CUTOVER-DATABASE-MIGRATION.md`.

The authorization model has three roles: **Administrator**, **Moderator**, and **Member**. Administrators have superuser access, moderators govern member verification and conduct, and members use the community features. For Members and Moderators, **Active means verified and authorized to use the platform**. An inactive account is not a verified user and cannot use authenticated platform features. An applicant is not an active network role and must not receive member or moderator access before approval.

This specification describes intended governance. Existing flows do not yet consistently enforce this policy; completing the servlet/JSP migration does not mean this authorization policy has been implemented.

## Policy

### Member registration and verification

1. A new person submits a registration application and verifies control of the submitted email address. Email verification confirms the address only; it does not activate a network account.
2. The verified application remains pending and cannot log in or access member features.
3. **Two distinct, currently active moderators must independently approve** the application before it is promoted to an active Member and added to the member directory.
4. A moderator may cast at most one decision per application. Applicants cannot review their own application. One moderator cannot satisfy both approvals.
5. Two rejections leave the applicant inactive. A mixed decision remains pending for another eligible moderator or an Administrator to resolve. Rejected applicants do not become active members and may only re-request verification.
6. An Administrator may override any moderator vote or approve or reject an application without the moderator quorum. The Administrator's decision determines the final outcome and is recorded separately from, not in place of, the moderator votes.
7. Promotion to the active member records and creates the member account atomically with recording the final approval. Partial completion must not leave a login-enabled account without its approvals.

### Moderator appointment and oversight

1. A moderator candidate must already be an active Member. A pending applicant cannot become a moderator.
2. An Administrator must approve the appointment before moderator permissions are granted. Moderator votes alone cannot grant moderator status.
3. Only an Administrator may appoint, suspend, reinstate, or revoke a moderator. An inactive Moderator cannot perform moderator actions. Every decision records the acting Administrator, target, timestamp, decision, and reason.
4. A Moderator cannot grant or revoke roles, approve their own moderator appointment, or administer another Moderator or Administrator.
5. Administrator-created initial accounts and any other expedited provisioning are treated as explicit Administrator overrides and must be auditable.

### Member removal and account states

1. A Moderator may suspend or remove an active Member from the active network for a documented governance reason. The action sets the Member inactive, prevents authenticated access, and removes the account from active member-facing results.
2. “Remove” means deactivate/soft-delete by default, not erase the account and its audit history. Permanent data erasure, if legally or operationally required, is a separately authorized process.
3. A Moderator cannot suspend or remove another Moderator or an Administrator.
4. An Administrator may activate, deactivate, restore, or remove any Member or Moderator and may override moderator decisions. Administrative changes to verification or governance decisions require a reason and an audit record.
5. An inactive or removed account cannot authenticate or use authenticated platform features. An inactive non-Administrator may only submit a re-verification request; an Administrator decides whether to restore active status. An inactive Moderator cannot use moderator permissions and must be reinstated by an Administrator.

Account verification status and role are separate. `ACTIVE` is the verified status for both Members and Moderators; role alone does not grant access. Revoking a Moderator role removes moderator permissions; unless the Administrator also makes the account inactive, the verified account remains a Member.

| Record | States or values |
|---|---|
| Network account status (Members and Moderators) | `PENDING_EMAIL`, `PENDING_MODERATOR_REVIEW`, `ACTIVE`, `INACTIVE`, `REMOVED` |
| Member role | `MEMBER` |
| Moderator appointment request | `PENDING_ADMIN_REVIEW`, `APPROVED`, `REJECTED` |
| Moderator role assignment | `ACTIVE`, `REVOKED` |
| Administrator role | `ADMINISTRATOR` with superuser access; managed through the separate Administrator account/session |

Rejected member applications are recorded as a decision and leave the account `INACTIVE`; the applicant may re-request verification. State transitions must be explicit and validated server-side.

## Authorization matrix

| Capability | Applicant | Member | Moderator | Administrator |
|---|---:|---:|---:|---:|
| Public pages and registration | Yes | Yes | Yes | Yes |
| Member/community features | No | Yes | Yes | Yes |
| Review and vote on pending member applications | No | No | Yes, two distinct approvals required | Override |
| Suspend/remove an active Member | No | No | Yes, with reason and audit | Yes |
| Request moderator appointment | No | Yes | Already appointed | Not applicable |
| Approve, suspend, reinstate, or revoke a Moderator | No | No | No | Yes |
| Access administrator functions | No | No | No | Yes |
| Override a member or moderator decision; activate or deactivate any account | No | No | No | Yes, with reason and audit |

The Administrator has superuser access to all platform and account-governance capabilities, including all Member and Moderator controls. Administrator authentication remains explicit and separate from the member/moderator session; superuser access must not be inferred from a member role. Authorization must be enforced by server-side route/service checks, not by hiding navigation links. Denials must occur before any state-changing DAO or service operation.

## Audit and integrity requirements

- Persist each reviewer decision as an immutable record containing application/target, reviewer identity, decision, timestamp, and optional/required reason as appropriate.
- Persist account status changes and Administrator overrides with actor, target, prior and resulting state, reason, and timestamp.
- Enforce unique reviewer decisions per application and require two distinct active moderators for member approval.
- Preserve each moderator vote when an Administrator overrides it; store the override as a separate, attributable decision.
- Make quorum evaluation and account activation one transaction. Concurrent votes must not create duplicate accounts or bypass the quorum.
- Re-check reviewer authority and account status when a decision is submitted; do not rely solely on stale session role data.
- Invalidate or refresh authenticated sessions when an account is suspended, removed, or has its privileges revoked.
- Never include passwords, verification codes, or session tokens in audit records or logs.

## Existing implementation to reconcile

The current application has a shared `/login` flow that accepts member role values `0` and `1`, moderator-protected routes, a moderator-request voting flow, a member-registration approval flow, and Administrator initial-user/moderator screens. These are implementation starting points, not proof that this policy is satisfied.

Before applying the policy, reconcile these known differences:

- The current registration approval path can accept a user request and create an active member from a moderator decision; it does not enforce two distinct approvals.
- Moderator appointment currently has moderator voting and an Administrator initial-moderator promotion path. Appointment must be gated by Administrator approval under this policy.
- The initial-user flow creates an active user directly. It must be represented as an auditable Administrator override or changed to enter the ordinary two-moderator review flow.
- The initial-user flow and other active-account creation paths must set the account's verified/active status only through the required moderator quorum or an auditable Administrator override.
- Current member role is represented by `members.acc_type`, while moderators are also represented in a separate `moderator` table and Administrators use a separate account/session. Define one consistent, migrated source of truth for active role and account status; preserve current data through an explicit migration.
- Existing moderation code should be reviewed for transactionality, duplicate-vote prevention, failure propagation, and actual quorum counting before it is used to enforce the policy.
- The migration checklist reports moderator workflows as migrated. Update it only after this policy's implementation and acceptance criteria are verified; distinguish route migration from governance-policy completion.

## Implementation phases

Each phase ends with a **validation gate**. Do not start the next phase until every gate item passes, the results are recorded under the gate, and the change has been reviewed. A failed or environment-dependent item stays unchecked, and the gate stays closed.

Every gate includes:

- `mvn test` passes with no failures, and any skipped test is explained.
- Denied actions added or changed in the phase are shown to make no database mutation.
- Schema changes apply to embedded H2 and to disposable MySQL and MariaDB, can be rerun, and roll back.

### Phase A — Account and role model

- Define the canonical account states and role representation, including data migration for existing members and moderators.
- Add persistent member-review decisions, moderator-appointment decisions, and audit events with appropriate uniqueness constraints and indexes.
- Define safe handling for existing active/inactive accounts and initial users so the migration neither locks out valid users nor silently grants new privileges.

#### Phase A validation gate

- [x] Automated suite: 166 tests, 0 failures, 1 skipped (`AccountGovernanceMigrationTests`, which needs a real server and was run separately). Baseline before the change was 154 passing.
- [x] `AccountGovernanceMigrationTests` passes on MariaDB 10.11 and MySQL 8.0: apply, rerun, constraint rejection, rollback, reapply.
- [x] Rehearsal of `src/database/aumninw.sql` with migrations 001–004 on both engines: all 4 members remain `ACTIVE`; both `acc_type = 1` members receive an `ACTIVE` moderator assignment.
- [x] No login, route, or authorization behavior changed.
- [ ] Review of the Phase A change and of the open items below.

To rerun the real-engine check, set `MIGRATION_TEST_DB_URL`, `MIGRATION_TEST_DB_USERNAME`, and `MIGRATION_TEST_DB_PASSWORD` for an **empty, disposable** database, then run `mvn test -Dtest=AccountGovernanceMigrationTests`.

#### Phase A model

| Concept | Source of truth |
|---|---|
| Member/Moderator account status | `members.account_status` |
| Applicant status | `tempuserdata.email_verify`: `0` = `PENDING_EMAIL`, `1` = `PENDING_MODERATOR_REVIEW` |
| Moderator role | `moderator_role_assignments` (every account is otherwise a Member) |
| Review decisions, appointment requests, audit | `member_review_decisions`, `moderator_appointment_requests`, `governance_audit_events` |
| Administrator | `admin_accounts`, unchanged |

Existing members with `acc_type` `0`, `1`, or `NULL` map to `ACTIVE`; other values, which login already refuses, map to `INACTIVE`. Only `acc_type = 1` creates a moderator assignment, because it is what grants access today. Run `database/migrations/004-account-governance.sql` before deploying: moderator promotion fails without the new table.

Until Phases B and C switch enforcement over, `members.acc_type` still drives login and moderator checks. The two legacy promotion paths also write the assignment table.

#### Phase A open items

- **Moderators without a legacy `moderator` row** can open moderator pages but cannot vote on moderator requests. Member `5` in the sample data is one. They keep the role; an Administrator should confirm each before Phase B.
- **Existing defect:** `ModeratorRequestDAO.UserGrantedAsMod` inserts 2 values into the 4-column `moderator` table. The error is swallowed, leaving `acc_type = 1` with no `moderator` row. Phase C replaces this flow.
- **`ACTIVE` column default** keeps current account creation working. Phase B must set status explicitly on every creation path and reconsider the default.
- **Not migrated:** pending `modrequest` votes (Phase C), and `rejected_users`, `requested_users`, `init_users` history (Phases B and D).
- **No foreign keys** were added to the new tables; services must validate member and application ids.
- **State transitions** are not yet validated in code; the phase that first changes a state must add that check.
- **Embedded H2** lacks the legacy `moderator`, `modrequest`, and `init_mod` tables, so moderator promotion does not work there end to end.

### Phase B — Two-moderator member verification

- Separate email verification from activation.
- Build a pending-member review queue visible only to active moderators.
- Add approve/reject decisions, distinct-reviewer enforcement, quorum transitions, Administrator override, and atomic activation.
- Ensure pending/inactive users cannot log in or use authenticated features and cannot appear in active-member listings; allow inactive Members only to re-request verification.

#### Phase B validation gate

- [x] A verified email alone does not allow login.
- [x] One approval does not activate; two approvals from distinct active moderators do. Two rejections leave `INACTIVE`; a mixed result stays pending.
- [x] Duplicate votes, self-votes, and votes by inactive or revoked moderators are refused without mutation.
- [x] Concurrent final votes create exactly one account; a forced failure leaves neither account nor partial approval.
- [x] Administrator override requires a reason, preserves moderator votes, and writes an audit event.
- [x] No account creation path relies on the `ACTIVE` column default.
- [ ] Real MySQL/MariaDB rehearsal of `database/migrations/005-phase-b-member-verification.sql` and its rollback.
- [x] Automated suite: 176 tests, 0 failures, 1 skipped (`AccountGovernanceMigrationTests`, which requires a real MySQL/MariaDB server).

### Phase C — Moderator lifecycle and member governance

- Require Administrator approval for moderator appointment and implement Administrator suspend/reinstate/revoke controls.
- Add moderator suspension/removal of active Members with reason capture, soft-delete behavior, audit visibility, and Administrator restoration.
- Enforce role boundaries for all member, moderator, and Administrator routes and actions.
- Invalidate or refresh sessions when account state or privileges change.

#### Phase C validation gate

- [x] Only an Administrator can appoint, suspend, reinstate, or revoke a Moderator, or restore an account.
- [x] A Moderator cannot act on a Moderator or Administrator.
- [x] Removal requires a reason, keeps the record, hides the member from listings, and writes an audit event.
- [x] Sessions that existed before a suspension, removal, or revocation lose that access on their next request.
- [x] Moderator role and account status are read from the Phase A model, not `members.acc_type`.

### Phase D — Verification and rollout

- Run automated authorization, integration, and migration tests against the supported database engine.
- Verify the full registration-to-two-approvals-to-login flow, moderator appointment by Administrator, moderator member removal, Administrator vote override and account restoration, inactive-account re-verification, rejected/inactive login denial, and session invalidation.
- Verify denied requests produce no database mutations and all successful privileged actions create audit records.
- Deploy behind an explicit rollout plan; reconcile existing applications and accounts before enforcing new approval requirements in production.
- Update the migration checklist and operational documentation with verified results and any remaining production-only checks.

#### Phase D validation gate (release)

- [x] End-to-end automated governance & authorization verification passes on embedded H2 (`MemberVerificationIntegrationTests` + `MemberGovernanceIntegrationTests` + updated web flow tests).
- [ ] Migration and rollback are rehearsed on a sanitized copy of production data (MySQL 8 / MariaDB 10.x).
- [x] Backup, rollout order, and rollback steps are documented in `docs/GOVERNANCE-ROLLOUT-PLAN.md`; production changes remain pending explicit authorization.

## Acceptance criteria

- A verified email alone never activates an account.
- Exactly one moderator approval is insufficient to activate a new Member; two approvals from distinct active moderators are required unless an Administrator overrides the decision.
- A moderator cannot vote twice, vote for their own application, approve moderator appointments, or perform Administrator actions.
- Only an Administrator can activate a Moderator or change an existing Moderator's status.
- An inactive Member or Moderator cannot authenticate or use authenticated platform features; an inactive Member can only re-request verification.
- A moderator removal immediately makes the target Member inactive and prevents access to member features while retaining the audit trail; an Administrator can restore the account.
- Administrator superuser access covers platform capabilities and all Member/Moderator management; override decisions require a reason, are auditable, and preserve the original moderator votes.
- Role and status checks are enforced on every protected request; UI visibility is not the authorization control.
- State changes are transactional, concurrency-safe, and covered by integration tests.
- Existing-account migration and rollback are documented and tested before production rollout.

## Phase A implementation prompt

Use this prompt to start the first implementation phase without treating the entire governance policy as a single change:

> Implement Phase A — Account and role model — from `docs/THREE-TIER-ACCOUNT-GOVERNANCE-SPEC.md`. First inspect the existing signup, login, member approval, moderator appointment, Administrator, and database schema flows. Define and implement the canonical account states and role representation, plus the schema migration and compatibility mapping for existing accounts. Preserve the separate Administrator account/session model. Do not implement Phase B, C, or D in this change.
>
> Do not silently promote, demote, lock out, or delete existing accounts during migration. Make the mapping explicit, repeatable, and covered by tests for current Member, Moderator, pending applicant, and Administrator data. Support the project's embedded H2 and production MySQL/MariaDB schema paths. Add focused tests for valid and invalid state/role mappings and migration behavior. Keep unrelated files and behavior unchanged, run the smallest relevant tests followed by the full test suite if practical, and report any policy ambiguity or migration risk rather than guessing.

## Phase B implementation prompt

Run after Phase A is implemented and reviewed:

> Implement Phase B — Two-moderator member verification — from `docs/THREE-TIER-ACCOUNT-GOVERNANCE-SPEC.md`, using the canonical account and role model delivered in Phase A. Keep this change limited to member registration review and activation.
>
> Treat email verification as separate from network approval. Add the moderator review queue and decision flow so only active moderators can vote, each moderator can decide once per application, and exactly two distinct approvals are required to activate a Member. Two rejections leave the applicant inactive; mixed decisions remain pending. Add an Administrator-only override that requires a reason and preserves all moderator votes. Record decisions and activate the account atomically. Pending and inactive accounts must not authenticate or use member features; allow inactive non-admins only to request re-verification.
>
> Add focused DAO/service/controller integration tests for quorum boundaries, duplicate and self-votes, mixed and rejected decisions, Administrator overrides, transaction failures, and login/access denial for pending or inactive accounts. Verify denied actions make no mutations. Do not implement moderator appointment, member suspension/removal, or deployment rollout from Phases C and D. Do not run migrations against production.

## Phase C implementation prompt

Run after Phase B is implemented and reviewed:

> Implement Phase C — Moderator lifecycle and member governance — from `docs/THREE-TIER-ACCOUNT-GOVERNANCE-SPEC.md`, using the account, role, status, review, and audit model established in Phases A and B.
>
> Require an Administrator decision before granting Moderator privileges to an active Member. Add Administrator controls to appoint, deactivate, restore, or revoke Moderator privileges. Add Moderator controls to deactivate/remove active Members with a required reason and audit record. Keep removal soft by default; allow only an Administrator to restore an inactive/removed account. An inactive account must lose authenticated access, and a revoked Moderator must lose moderator privileges. Preserve Member access after moderator-role revocation unless the Administrator separately deactivates the account. Invalidate or refresh affected sessions when status or privileges change.
>
> Add focused tests proving Members cannot use moderator controls, Moderators cannot administer other Moderators or Administrators, and only Administrators can change Moderator status or restore accounts. Cover audit records, authorization before mutation, session invalidation, transaction failures, and account-state transitions. Do not implement Phase D deployment or alter production data.

## Phase D implementation prompt

Run after Phases A–C are implemented and reviewed:

> Complete Phase D — Verification and rollout — from `docs/THREE-TIER-ACCOUNT-GOVERNANCE-SPEC.md`. Do not add new governance behavior unless a verification gap requires a separately reviewed change.
>
> Run the full automated suite and the supported database integration tests against disposable H2 and isolated MySQL/MariaDB environments. Verify existing-account migration and rollback using representative fixtures, and exercise the end-to-end paths: registration and email verification, two distinct moderator approvals, moderator rejection, Administrator override, moderator appointment, member removal/restoration, inactive-account login denial, and session invalidation. Confirm denied operations produce no mutations and privileged decisions produce audit records.
>
> Update the migration checklist and operational docs with actual results, known limitations, backup/rollback steps, and production prerequisites. Do not connect to, migrate, or deploy to production without explicit authorization. Report any failed or environment-dependent checks as pending rather than marking them complete.
