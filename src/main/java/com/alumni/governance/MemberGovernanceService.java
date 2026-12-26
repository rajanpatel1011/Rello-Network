package com.alumni.governance;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Canonical Phase C service for moderator lifecycle (Administrator-only
 * appointment, revocation, suspension, reinstatement), moderator soft-removal
 * of active members, account state transitions, and governance audit visibility.
 *
 * <p>Reads role and status strictly from the Phase A model
 * ({@code members.account_status} and {@code moderator_role_assignments.status}),
 * never from {@code members.acc_type}.
 */
@Service
public class MemberGovernanceService {
    private static final String ACTOR_ADMIN = "ADMINISTRATOR";
    private static final String ACTOR_MODERATOR = "MODERATOR";
    private static final String ACTOR_MEMBER = "MEMBER";
    private static final String TARGET_MEMBER = "MEMBER";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactionTemplate;

    public MemberGovernanceService(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /** Canonical account status and moderator role state read from Phase A tables. */
    public Optional<AccountState> findAccountState(int memberId) {
        List<AccountState> rows = jdbc.query(
                "SELECT m.account_status, a.status AS mod_status "
                        + "FROM members m "
                        + "LEFT JOIN moderator_role_assignments a ON a.member_id = m.m_Id "
                        + "WHERE m.m_Id = ?",
                (rs, rowNum) -> new AccountState(
                        AccountStatus.valueOf(rs.getString("account_status")),
                        rs.getString("mod_status") == null
                                ? null
                                : ModeratorRoleStatus.valueOf(rs.getString("mod_status"))),
                memberId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    /** Returns true iff the member exists, is ACTIVE, and has an ACTIVE moderator assignment. */
    public boolean isActiveModerator(int memberId) {
        return findAccountState(memberId)
                .map(state -> state.accountStatus() == AccountStatus.ACTIVE
                        && state.moderatorRoleStatus() == ModeratorRoleStatus.ACTIVE)
                .orElse(false);
    }

    /** Active member submits a request for Administrator approval to become a moderator. */
    public void submitModeratorAppointmentRequest(int memberId) {
        transactionTemplate.executeWithoutResult(status -> {
            AccountState state = findAccountState(memberId)
                    .orElseThrow(() -> new GovernanceException(
                            GovernanceException.Kind.NOT_FOUND, "Member was not found."));
            if (state.accountStatus() != AccountStatus.ACTIVE) {
                throw new GovernanceException(GovernanceException.Kind.FORBIDDEN,
                        "Only active members may request moderator appointment.");
            }
            if (state.moderatorRoleStatus() == ModeratorRoleStatus.ACTIVE) {
                throw new GovernanceException(GovernanceException.Kind.CONFLICT,
                        "Member is already an active moderator.");
            }
            try {
                jdbc.update(
                        "INSERT INTO moderator_appointment_requests (member_id, status) VALUES (?, ?)",
                        memberId, ModeratorAppointmentStatus.PENDING_ADMIN_REVIEW.name());
            } catch (DuplicateKeyException exception) {
                throw new GovernanceException(GovernanceException.Kind.CONFLICT,
                        "A moderator appointment request is already pending for this member.", exception);
            }
            writeAudit(ACTOR_MEMBER, (long) memberId, TARGET_MEMBER, memberId,
                    "MODERATOR_APPOINTMENT_REQUESTED",
                    state.accountStatus().name(), state.accountStatus().name(),
                    "Requested moderator appointment.");
        });
    }

    /** Administrator approves or rejects a pending moderator appointment request. */
    public void decideModeratorAppointment(long requestId, Long adminId, boolean approve, String rawReason) {
        requireAdminId(adminId);
        String reason = normalizeReason(rawReason, true);

        transactionTemplate.executeWithoutResult(status -> {
            List<AppointmentRow> rows = jdbc.query(
                    "SELECT id, member_id, status FROM moderator_appointment_requests WHERE id = ? FOR UPDATE",
                    (rs, rowNum) -> new AppointmentRow(
                            rs.getLong("id"),
                            rs.getInt("member_id"),
                            rs.getString("status")),
                    requestId);
            if (rows.isEmpty()) {
                throw new GovernanceException(GovernanceException.Kind.NOT_FOUND,
                        "Moderator appointment request was not found.");
            }
            AppointmentRow request = rows.get(0);
            if (!ModeratorAppointmentStatus.PENDING_ADMIN_REVIEW.name().equals(request.status())) {
                throw new GovernanceException(GovernanceException.Kind.CONFLICT,
                        "Moderator appointment request has already been decided.");
            }

            if (approve) {
                AccountState targetState = findAccountState(request.memberId())
                        .orElseThrow(() -> new GovernanceException(
                                GovernanceException.Kind.NOT_FOUND, "Target member was not found."));
                if (targetState.accountStatus() != AccountStatus.ACTIVE) {
                    throw new GovernanceException(GovernanceException.Kind.CONFLICT,
                            "Only active members can be appointed as moderators.");
                }
                upsertModeratorAssignment(request.memberId(), ModeratorRoleStatus.ACTIVE);
                jdbc.update("UPDATE members SET acc_type = 1 WHERE m_Id = ?", request.memberId());
                jdbc.update(
                        "UPDATE moderator_appointment_requests "
                                + "SET status = ?, decided_by_admin_id = ?, decided_at = CURRENT_TIMESTAMP, reason = ? "
                                + "WHERE id = ?",
                        ModeratorAppointmentStatus.APPROVED.name(), adminId, reason, requestId);
                writeAudit(ACTOR_ADMIN, adminId, TARGET_MEMBER, request.memberId(),
                        "MODERATOR_APPOINTMENT_APPROVED",
                        targetState.accountStatus().name(), targetState.accountStatus().name(), reason);
            } else {
                jdbc.update(
                        "UPDATE moderator_appointment_requests "
                                + "SET status = ?, decided_by_admin_id = ?, decided_at = CURRENT_TIMESTAMP, reason = ? "
                                + "WHERE id = ?",
                        ModeratorAppointmentStatus.REJECTED.name(), adminId, reason, requestId);
                writeAudit(ACTOR_ADMIN, adminId, TARGET_MEMBER, request.memberId(),
                        "MODERATOR_APPOINTMENT_REJECTED",
                        null, null, reason);
            }
        });
    }

    /** Administrator directly appoints an active Member as a Moderator. */
    public void appointModerator(int memberId, Long adminId, String rawReason) {
        requireAdminId(adminId);
        String reason = normalizeReason(rawReason, true);

        transactionTemplate.executeWithoutResult(status -> {
            AccountState state = findAccountState(memberId)
                    .orElseThrow(() -> new GovernanceException(
                            GovernanceException.Kind.NOT_FOUND, "Member was not found."));
            if (state.accountStatus() != AccountStatus.ACTIVE) {
                throw new GovernanceException(GovernanceException.Kind.CONFLICT,
                        "Only active members can be appointed as moderators.");
            }
            upsertModeratorAssignment(memberId, ModeratorRoleStatus.ACTIVE);
            jdbc.update("UPDATE members SET acc_type = 1 WHERE m_Id = ?", memberId);
            writeAudit(ACTOR_ADMIN, adminId, TARGET_MEMBER, memberId,
                    "MODERATOR_APPOINTED",
                    state.moderatorRoleStatus() == null ? "NONE" : state.moderatorRoleStatus().name(),
                    ModeratorRoleStatus.ACTIVE.name(),
                    reason);
        });
    }

    /**
     * Administrator revokes a member's Moderator role while preserving their
     * underlying Member account status.
     */
    public void revokeModerator(int memberId, Long adminId, String rawReason) {
        requireAdminId(adminId);
        String reason = normalizeReason(rawReason, true);

        transactionTemplate.executeWithoutResult(status -> {
            AccountState state = findAccountState(memberId)
                    .orElseThrow(() -> new GovernanceException(
                            GovernanceException.Kind.NOT_FOUND, "Member was not found."));
            upsertModeratorAssignment(memberId, ModeratorRoleStatus.REVOKED);
            jdbc.update("UPDATE members SET acc_type = 0 WHERE m_Id = ?", memberId);
            writeAudit(ACTOR_ADMIN, adminId, TARGET_MEMBER, memberId,
                    "MODERATOR_REVOKED",
                    state.moderatorRoleStatus() == null ? "NONE" : state.moderatorRoleStatus().name(),
                    ModeratorRoleStatus.REVOKED.name(),
                    reason);
        });
    }

    /**
     * Active Moderator soft-removes an active Member with a required reason.
     * Cannot target self, another Moderator, or an already inactive/removed account.
     */
    public void removeMemberByModerator(int targetMemberId, int actorModeratorId, String rawReason) {
        String reason = normalizeReason(rawReason, true);

        transactionTemplate.executeWithoutResult(status -> {
            if (!isActiveModerator(actorModeratorId)) {
                throw new GovernanceException(GovernanceException.Kind.FORBIDDEN,
                        "An active moderator role is required.");
            }
            if (targetMemberId == actorModeratorId) {
                throw new GovernanceException(GovernanceException.Kind.FORBIDDEN,
                        "Moderators cannot remove their own account.");
            }
            AccountState target = findAccountState(targetMemberId)
                    .orElseThrow(() -> new GovernanceException(
                            GovernanceException.Kind.NOT_FOUND, "Member was not found."));
            if (target.moderatorRoleStatus() == ModeratorRoleStatus.ACTIVE) {
                throw new GovernanceException(GovernanceException.Kind.FORBIDDEN,
                        "Moderators cannot suspend or remove another moderator.");
            }
            if (target.accountStatus() != AccountStatus.ACTIVE) {
                throw new GovernanceException(GovernanceException.Kind.CONFLICT,
                        "Only active members can be removed.");
            }

            jdbc.update("UPDATE members SET account_status = ? WHERE m_Id = ?",
                    AccountStatus.REMOVED.name(), targetMemberId);
            writeAudit(ACTOR_MODERATOR, (long) actorModeratorId, TARGET_MEMBER, targetMemberId,
                    "MEMBER_REMOVED_BY_MODERATOR",
                    AccountStatus.ACTIVE.name(), AccountStatus.REMOVED.name(), reason);
        });
    }

    /**
     * Administrator activates, deactivates (suspends), restores, or soft-removes
     * any Member or Moderator account with a required reason and audit record.
     */
    public void changeAccountStatusByAdmin(int targetMemberId, Long adminId,
                                           AccountStatus newStatus, String rawReason) {
        requireAdminId(adminId);
        if (newStatus != AccountStatus.ACTIVE
                && newStatus != AccountStatus.INACTIVE
                && newStatus != AccountStatus.REMOVED) {
            throw new GovernanceException(GovernanceException.Kind.BAD_REQUEST,
                    "Target account status must be ACTIVE, INACTIVE, or REMOVED.");
        }
        String reason = normalizeReason(rawReason, true);

        transactionTemplate.executeWithoutResult(status -> {
            AccountState current = findAccountState(targetMemberId)
                    .orElseThrow(() -> new GovernanceException(
                            GovernanceException.Kind.NOT_FOUND, "Member was not found."));
            jdbc.update("UPDATE members SET account_status = ? WHERE m_Id = ?",
                    newStatus.name(), targetMemberId);
            writeAudit(ACTOR_ADMIN, adminId, TARGET_MEMBER, targetMemberId,
                    "ADMIN_ACCOUNT_STATUS_CHANGED",
                    current.accountStatus().name(), newStatus.name(), reason);
        });
    }

    /** Administrator removes a candidate from the legacy {@code init_users} moderator queue. */
    public void removeFromInitialModeratorQueue(int memberId, Long adminId, String rawReason) {
        requireAdminId(adminId);
        String reason = normalizeReason(rawReason, false);
        String auditReason = reason != null ? reason : "Removed from initial moderator queue by administrator";

        transactionTemplate.executeWithoutResult(status -> {
            int deleted = jdbc.update("DELETE FROM init_users WHERE m_Id = ?", memberId);
            if (deleted == 0) {
                throw new GovernanceException(GovernanceException.Kind.NOT_FOUND,
                        "Initial moderator queue entry was not found.");
            }
            writeAudit(ACTOR_ADMIN, adminId, TARGET_MEMBER, memberId,
                    "INITIAL_MODERATOR_QUEUE_REMOVED", null, null, auditReason);
        });
    }

    /** Clears a member from {@code init_users} if present after promotion. */
    public void clearInitialModeratorQueueEntry(int memberId) {
        jdbc.update("DELETE FROM init_users WHERE m_Id = ?", memberId);
    }

    /** Administrator deletes a moderator appointment request while recording an audit event. */
    public void deleteAppointmentRequest(long requestId, Long adminId, String rawReason) {
        requireAdminId(adminId);
        String reason = normalizeReason(rawReason, false);
        String auditReason = reason != null ? reason : "Moderator appointment request deleted by administrator";

        transactionTemplate.executeWithoutResult(status -> {
            List<Integer> memberIds = jdbc.queryForList(
                    "SELECT member_id FROM moderator_appointment_requests WHERE id = ?",
                    Integer.class, requestId);
            if (memberIds.isEmpty()) {
                throw new GovernanceException(GovernanceException.Kind.NOT_FOUND,
                        "Moderator appointment request was not found.");
            }
            int memberId = memberIds.get(0);
            jdbc.update("DELETE FROM moderator_appointment_requests WHERE id = ?", requestId);
            writeAudit(ACTOR_ADMIN, adminId, TARGET_MEMBER, memberId,
                    "MODERATOR_APPOINTMENT_DELETED", null, null, auditReason);
        });
    }

    /** Returns all members with their Phase A account status and moderator role assignment. */
    public List<ManagedMemberView> listMembersForAdmin() {
        return jdbc.query(
                "SELECT m.m_Id, m.f_name, m.l_name, m.email_Id, m.account_status, "
                        + "COALESCE(a.status, 'NONE') AS mod_status, b.Branch_Name, p.Passout_yr "
                        + "FROM members m "
                        + "LEFT JOIN moderator_role_assignments a ON a.member_id = m.m_Id "
                        + "LEFT JOIN branch b ON m.b_Id = b.b_Id "
                        + "LEFT JOIN passout_year p ON m.p_Id = p.p_Id "
                        + "ORDER BY m.m_Id ASC",
                (rs, rowNum) -> new ManagedMemberView(
                        rs.getInt("m_Id"),
                        rs.getString("f_name"),
                        rs.getString("l_name"),
                        rs.getString("email_Id"),
                        rs.getString("Branch_Name"),
                        rs.getString("Passout_yr"),
                        AccountStatus.valueOf(rs.getString("account_status")),
                        rs.getString("mod_status")));
    }

    /** Returns active non-moderator members eligible for moderator governance review. */
    public List<ManagedMemberView> listActiveMembersForModerator() {
        return jdbc.query(
                "SELECT m.m_Id, m.f_name, m.l_name, m.email_Id, m.account_status, "
                        + "COALESCE(a.status, 'NONE') AS mod_status, b.Branch_Name, p.Passout_yr "
                        + "FROM members m "
                        + "LEFT JOIN moderator_role_assignments a ON a.member_id = m.m_Id "
                        + "LEFT JOIN branch b ON m.b_Id = b.b_Id "
                        + "LEFT JOIN passout_year p ON m.p_Id = p.p_Id "
                        + "WHERE m.account_status = 'ACTIVE' AND (a.status IS NULL OR a.status <> 'ACTIVE') "
                        + "ORDER BY m.f_name ASC, m.l_name ASC",
                (rs, rowNum) -> new ManagedMemberView(
                        rs.getInt("m_Id"),
                        rs.getString("f_name"),
                        rs.getString("l_name"),
                        rs.getString("email_Id"),
                        rs.getString("Branch_Name"),
                        rs.getString("Passout_yr"),
                        AccountStatus.valueOf(rs.getString("account_status")),
                        rs.getString("mod_status")));
    }

    /** Returns moderator appointment requests ordered pending first. */
    public List<AppointmentRequestView> listAppointmentRequests() {
        return jdbc.query(
                "SELECT r.id, r.member_id, m.f_name, m.l_name, m.email_Id, r.status, "
                        + "r.requested_at, r.decided_by_admin_id, r.decided_at, r.reason "
                        + "FROM moderator_appointment_requests r "
                        + "JOIN members m ON m.m_Id = r.member_id "
                        + "ORDER BY CASE WHEN r.status = 'PENDING_ADMIN_REVIEW' THEN 0 ELSE 1 END, r.requested_at DESC",
                (rs, rowNum) -> new AppointmentRequestView(
                        rs.getLong("id"),
                        rs.getInt("member_id"),
                        rs.getString("f_name"),
                        rs.getString("l_name"),
                        rs.getString("email_Id"),
                        ModeratorAppointmentStatus.valueOf(rs.getString("status")),
                        rs.getTimestamp("requested_at"),
                        rs.getObject("decided_by_admin_id", Long.class),
                        rs.getTimestamp("decided_at"),
                        rs.getString("reason")));
    }

    /** Returns recent governance audit events, newest first. */
    public List<AuditEventView> listAuditEvents(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        return jdbc.query(
                "SELECT id, actor_type, actor_id, target_type, target_id, action, "
                        + "prior_state, new_state, reason, created_at "
                        + "FROM governance_audit_events ORDER BY id DESC LIMIT " + safeLimit,
                (rs, rowNum) -> new AuditEventView(
                        rs.getLong("id"),
                        rs.getString("actor_type"),
                        rs.getObject("actor_id", Long.class),
                        rs.getString("target_type"),
                        rs.getInt("target_id"),
                        rs.getString("action"),
                        rs.getString("prior_state"),
                        rs.getString("new_state"),
                        rs.getString("reason"),
                        rs.getTimestamp("created_at")));
    }

    private void upsertModeratorAssignment(int memberId, ModeratorRoleStatus roleStatus) {
        int updated = jdbc.update(
                "UPDATE moderator_role_assignments SET status = ?, updated_at = CURRENT_TIMESTAMP WHERE member_id = ?",
                roleStatus.name(), memberId);
        if (updated == 0) {
            jdbc.update(
                    "INSERT INTO moderator_role_assignments (member_id, status) VALUES (?, ?)",
                    memberId, roleStatus.name());
        }
    }

    private void writeAudit(String actorType, Long actorId, String targetType, int targetId,
                            String action, String priorState, String newState, String reason) {
        jdbc.update(
                "INSERT INTO governance_audit_events "
                        + "(actor_type, actor_id, target_type, target_id, action, prior_state, new_state, reason) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                actorType, actorId, targetType, targetId, action, priorState, newState, reason);
    }

    private void requireAdminId(Long adminId) {
        if (adminId == null || adminId <= 0) {
            throw new GovernanceException(GovernanceException.Kind.FORBIDDEN,
                    "Administrator authentication is required.");
        }
    }

    private String normalizeReason(String rawReason, boolean required) {
        String trimmed = rawReason == null ? null : rawReason.trim();
        if (trimmed == null || trimmed.isEmpty()) {
            if (required) {
                throw new GovernanceException(GovernanceException.Kind.BAD_REQUEST,
                        "A reason is required for this governance action.");
            }
            return null;
        }
        if (trimmed.length() > 500) {
            throw new GovernanceException(GovernanceException.Kind.BAD_REQUEST,
                    "Reason must be 500 characters or fewer.");
        }
        return trimmed;
    }

    public record AccountState(AccountStatus accountStatus, ModeratorRoleStatus moderatorRoleStatus) {
        public int effectiveRole() {
            return accountStatus == AccountStatus.ACTIVE
                    && moderatorRoleStatus == ModeratorRoleStatus.ACTIVE ? 1 : 0;
        }
    }

    public record ManagedMemberView(
            int memberId,
            String firstName,
            String lastName,
            String emailId,
            String branchName,
            String passoutYear,
            AccountStatus accountStatus,
            String moderatorRoleStatus
    ) {
    }

    public record AppointmentRequestView(
            long requestId,
            int memberId,
            String firstName,
            String lastName,
            String emailId,
            ModeratorAppointmentStatus status,
            Timestamp requestedAt,
            Long decidedByAdminId,
            Timestamp decidedAt,
            String reason
    ) {
    }

    public record AuditEventView(
            long id,
            String actorType,
            Long actorId,
            String targetType,
            int targetId,
            String action,
            String priorState,
            String newState,
            String reason,
            Timestamp createdAt
    ) {
    }

    private record AppointmentRow(long id, int memberId, String status) {
    }
}
