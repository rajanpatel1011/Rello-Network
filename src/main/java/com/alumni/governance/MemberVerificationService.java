package com.alumni.governance;

import java.security.SecureRandom;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.List;
import java.util.Locale;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Canonical Phase B service for two-moderator member verification, administrator
 * overrides, atomic member activation, and inactive-account re-verification requests.
 */
@Service
public class MemberVerificationService {
    public static final int REQUIRED_MODERATOR_APPROVALS = 2;
    public static final int REQUIRED_MODERATOR_REJECTIONS = 2;

    private static final String ACTOR_MODERATOR = "MODERATOR";
    private static final String ACTOR_ADMIN = "ADMINISTRATOR";
    private static final String ACTOR_MEMBER = "MEMBER";
    private static final String ACTOR_SYSTEM = "SYSTEM";
    private static final String TARGET_APPLICATION = "APPLICATION";
    private static final String TARGET_MEMBER = "MEMBER";
    private static final char[] PASSWORD_ALPHABET =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789".toCharArray();
    private static final int GENERATED_PASSWORD_LENGTH = 10;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactionTemplate;
    private final SecureRandom random = new SecureRandom();

    public MemberVerificationService(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /** Returns true iff the member is currently ACTIVE and holds an ACTIVE moderator assignment. */
    public boolean isActiveModerator(int memberId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM members m "
                        + "JOIN moderator_role_assignments a ON m.m_Id = a.member_id "
                        + "WHERE m.m_Id = ? AND m.account_status = 'ACTIVE' AND a.status = 'ACTIVE'",
                Integer.class,
                memberId);
        return count != null && count > 0;
    }

    /** Returns pending email-verified applications for an active moderator. */
    public List<PendingApplication> listPendingApplicationsForModerator(int moderatorMemberId) {
        if (!isActiveModerator(moderatorMemberId)) {
            throw new GovernanceException(GovernanceException.Kind.FORBIDDEN,
                    "An active moderator role is required to view pending applications.");
        }
        return loadApplications("WHERE t.email_verify = 1 AND t.application_status = 'PENDING_MODERATOR_REVIEW'");
    }

    /** Returns email-verified pending and rejected applications for administrator oversight. */
    public List<PendingApplication> listApplicationsForAdmin() {
        return loadApplications(
                "WHERE t.email_verify = 1 AND t.application_status IN ('PENDING_MODERATOR_REVIEW', 'INACTIVE')");
    }

    /** Records one decision from an active moderator and evaluates quorum atomically. */
    public VerificationOutcome castModeratorDecision(
            int applicationId,
            int moderatorMemberId,
            ReviewDecision decision,
            String rawReason) {
        if (decision == null) {
            throw new GovernanceException(GovernanceException.Kind.BAD_REQUEST, "Review decision is required.");
        }
        String reason = normalizeReason(rawReason, false);

        return transactionTemplate.execute(status -> {
            // Re-check moderator authority against the database inside the transaction.
            List<ModeratorIdentity> moderators = jdbc.query(
                    "SELECT m.m_Id, m.email_Id, m.enr_No FROM members m "
                            + "JOIN moderator_role_assignments a ON m.m_Id = a.member_id "
                            + "WHERE m.m_Id = ? AND m.account_status = 'ACTIVE' AND a.status = 'ACTIVE'",
                    (rs, rowNum) -> new ModeratorIdentity(
                            rs.getInt("m_Id"),
                            rs.getString("email_Id"),
                            rs.getString("enr_No")),
                    moderatorMemberId);
            if (moderators.isEmpty()) {
                throw new GovernanceException(GovernanceException.Kind.FORBIDDEN,
                        "Only an active moderator may review member applications.");
            }
            ModeratorIdentity moderator = moderators.get(0);

            LockedApplication app = lockApplication(applicationId);
            if (app.emailVerify() != 1) {
                throw new GovernanceException(GovernanceException.Kind.CONFLICT,
                        "Applicant email must be verified before moderator review.");
            }
            if (!AccountStatus.PENDING_MODERATOR_REVIEW.name().equals(app.applicationStatus())) {
                throw new GovernanceException(GovernanceException.Kind.CONFLICT,
                        "Application is no longer pending moderator review.");
            }
            if (isSelfVote(moderator, app)) {
                throw new GovernanceException(GovernanceException.Kind.FORBIDDEN,
                        "Moderators cannot review their own application.");
            }

            Integer existing = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM member_review_decisions "
                            + "WHERE application_id = ? AND actor_type = ? AND actor_id = ?",
                    Integer.class,
                    applicationId, ACTOR_MODERATOR, (long) moderatorMemberId);
            if (existing != null && existing > 0) {
                throw new GovernanceException(GovernanceException.Kind.CONFLICT,
                        "You have already recorded a decision for this application.");
            }

            insertDecision(applicationId, ACTOR_MODERATOR, moderatorMemberId, decision, reason);
            writeAudit(ACTOR_MODERATOR, (long) moderatorMemberId, TARGET_APPLICATION, applicationId,
                    "MODERATOR_REVIEW_" + decision.name(),
                    app.applicationStatus(), app.applicationStatus(), reason);

            int approvals = countDistinctModeratorDecisions(applicationId, ReviewDecision.APPROVE);
            int rejections = countDistinctModeratorDecisions(applicationId, ReviewDecision.REJECT);

            if (approvals >= REQUIRED_MODERATOR_APPROVALS) {
                String generatedPassword = generatePassword();
                int memberId = activateApplication(app, generatedPassword);
                writeAudit(ACTOR_MODERATOR, (long) moderatorMemberId, TARGET_APPLICATION, applicationId,
                        "APPLICATION_APPROVED",
                        AccountStatus.PENDING_MODERATOR_REVIEW.name(), AccountStatus.ACTIVE.name(),
                        "Quorum reached (" + approvals + " distinct moderator approvals).");
                return new VerificationOutcome(
                        applicationId, AccountStatus.ACTIVE, approvals, rejections,
                        memberId, app.emailId(), generatedPassword);
            }
            if (rejections >= REQUIRED_MODERATOR_REJECTIONS) {
                jdbc.update(
                        "UPDATE tempuserdata SET application_status = 'INACTIVE' WHERE tempUID = ?",
                        applicationId);
                writeAudit(ACTOR_MODERATOR, (long) moderatorMemberId, TARGET_APPLICATION, applicationId,
                        "APPLICATION_REJECTED",
                        AccountStatus.PENDING_MODERATOR_REVIEW.name(), AccountStatus.INACTIVE.name(),
                        "Rejection quorum reached (" + rejections + " distinct moderator rejections).");
                return new VerificationOutcome(
                        applicationId, AccountStatus.INACTIVE, approvals, rejections,
                        null, app.emailId(), null);
            }
            return new VerificationOutcome(
                    applicationId, AccountStatus.PENDING_MODERATOR_REVIEW, approvals, rejections,
                    null, app.emailId(), null);
        });
    }

    /**
     * Records an explicit Administrator override without removing or modifying
     * any moderator votes, and applies the resulting state atomically.
     */
    public VerificationOutcome adminOverride(
            int applicationId,
            Long adminId,
            ReviewDecision decision,
            String rawReason) {
        if (adminId == null || adminId <= 0) {
            throw new GovernanceException(GovernanceException.Kind.FORBIDDEN,
                    "Administrator authentication is required.");
        }
        if (decision == null) {
            throw new GovernanceException(GovernanceException.Kind.BAD_REQUEST, "Override decision is required.");
        }
        String reason = normalizeReason(rawReason, true);

        return transactionTemplate.execute(status -> {
            LockedApplication app = lockApplication(applicationId);
            if (AccountStatus.ACTIVE.name().equals(app.applicationStatus())) {
                throw new GovernanceException(GovernanceException.Kind.CONFLICT,
                        "Application has already been activated.");
            }
            if (app.emailVerify() != 1) {
                throw new GovernanceException(GovernanceException.Kind.CONFLICT,
                        "Applicant email must be verified before overriding.");
            }

            insertDecision(applicationId, ACTOR_ADMIN, adminId, decision, reason);
            int approvals = countDistinctModeratorDecisions(applicationId, ReviewDecision.APPROVE);
            int rejections = countDistinctModeratorDecisions(applicationId, ReviewDecision.REJECT);

            if (decision == ReviewDecision.APPROVE) {
                String generatedPassword = generatePassword();
                int memberId = activateApplication(app, generatedPassword);
                writeAudit(ACTOR_ADMIN, adminId, TARGET_APPLICATION, applicationId,
                        "ADMIN_OVERRIDE_APPROVE",
                        app.applicationStatus(), AccountStatus.ACTIVE.name(), reason);
                return new VerificationOutcome(
                        applicationId, AccountStatus.ACTIVE, approvals, rejections,
                        memberId, app.emailId(), generatedPassword);
            }

            jdbc.update(
                    "UPDATE tempuserdata SET application_status = 'INACTIVE' WHERE tempUID = ?",
                    applicationId);
            writeAudit(ACTOR_ADMIN, adminId, TARGET_APPLICATION, applicationId,
                    "ADMIN_OVERRIDE_REJECT",
                    app.applicationStatus(), AccountStatus.INACTIVE.name(), reason);
            return new VerificationOutcome(
                    applicationId, AccountStatus.INACTIVE, approvals, rejections,
                    null, app.emailId(), null);
        });
    }

    /**
     * Records a re-verification request for an inactive member or rejected applicant
     * without changing account status.
     */
    public boolean requestReverification(String rawEmail, String rawReason) {
        if (rawEmail == null || rawEmail.isBlank()) {
            throw new GovernanceException(GovernanceException.Kind.BAD_REQUEST, "Email address is required.");
        }
        String email = rawEmail.trim();
        String reason = normalizeReason(rawReason, false);
        String auditReason = reason != null ? reason : "Re-verification requested.";

        return Boolean.TRUE.equals(transactionTemplate.execute(status -> {
            List<Integer> inactiveMembers = jdbc.queryForList(
                    "SELECT m_Id FROM members WHERE LOWER(email_Id) = LOWER(?) AND account_status = 'INACTIVE'",
                    Integer.class,
                    email);
            if (!inactiveMembers.isEmpty()) {
                int memberId = inactiveMembers.get(0);
                writeAudit(ACTOR_MEMBER, (long) memberId, TARGET_MEMBER, memberId,
                        "REVERIFICATION_REQUESTED",
                        AccountStatus.INACTIVE.name(), AccountStatus.INACTIVE.name(), auditReason);
                return true;
            }

            List<Integer> rejectedApplications = jdbc.queryForList(
                    "SELECT tempUID FROM tempuserdata "
                            + "WHERE LOWER(email_Id) = LOWER(?) AND application_status = 'INACTIVE' "
                            + "ORDER BY tempUID DESC",
                    Integer.class,
                    email);
            if (!rejectedApplications.isEmpty()) {
                int applicationId = rejectedApplications.get(0);
                writeAudit(ACTOR_SYSTEM, null, TARGET_APPLICATION, applicationId,
                        "REVERIFICATION_REQUESTED",
                        AccountStatus.INACTIVE.name(), AccountStatus.INACTIVE.name(), auditReason);
                return true;
            }
            return false;
        }));
    }

    /**
     * Administrator deletes a user registration application from {@code tempuserdata}
     * while preserving any historical {@code member_review_decisions} rows and logging an audit event.
     */
    public void deleteApplicationByAdmin(int applicationId, Long adminId, String rawReason) {
        if (adminId == null || adminId <= 0) {
            throw new GovernanceException(GovernanceException.Kind.FORBIDDEN,
                    "Administrator authentication is required.");
        }
        String reason = normalizeReason(rawReason, false);
        String auditReason = reason != null ? reason : "User verification application deleted by administrator";

        transactionTemplate.executeWithoutResult(status -> {
            LockedApplication app = lockApplication(applicationId);
            jdbc.update("DELETE FROM tempuserdata WHERE tempUID = ?", applicationId);
            writeAudit(ACTOR_ADMIN, adminId, TARGET_APPLICATION, applicationId,
                    "APPLICATION_DELETED_BY_ADMIN", app.applicationStatus(), "DELETED", auditReason);
        });
    }

    /** Writes an audit event for an Administrator-created initial user. */
    public void recordInitialUserCreation(Long adminId, int memberId, String reason) {
        writeAudit(ACTOR_ADMIN, adminId, TARGET_MEMBER, memberId,
                "INITIAL_USER_CREATED", null, AccountStatus.ACTIVE.name(),
                normalizeReason(reason, false));
    }

    private LockedApplication lockApplication(int applicationId) {
        List<LockedApplication> rows = jdbc.query(
                "SELECT tempUID, enr_no, f_name, l_name, gender, dob, email_Id, p_id, b_id, "
                        + "email_verify, application_status "
                        + "FROM tempuserdata WHERE tempUID = ? FOR UPDATE",
                (rs, rowNum) -> new LockedApplication(
                        rs.getInt("tempUID"),
                        rs.getString("enr_no"),
                        rs.getString("f_name"),
                        rs.getString("l_name"),
                        rs.getString("gender"),
                        rs.getTimestamp("dob"),
                        rs.getString("email_Id"),
                        rs.getInt("p_id"),
                        rs.getInt("b_id"),
                        rs.getInt("email_verify"),
                        rs.getString("application_status")),
                applicationId);
        if (rows.isEmpty()) {
            throw new GovernanceException(GovernanceException.Kind.NOT_FOUND, "Application was not found.");
        }
        return rows.get(0);
    }

    private void insertDecision(int applicationId, String actorType, long actorId,
                                ReviewDecision decision, String reason) {
        try {
            jdbc.update(
                    "INSERT INTO member_review_decisions "
                            + "(application_id, actor_type, actor_id, decision, reason) VALUES (?, ?, ?, ?, ?)",
                    applicationId, actorType, actorId, decision.name(), reason);
        } catch (DuplicateKeyException exception) {
            throw new GovernanceException(GovernanceException.Kind.CONFLICT,
                    "A decision from this reviewer already exists for this application.", exception);
        }
    }

    private int countDistinctModeratorDecisions(int applicationId, ReviewDecision decision) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT actor_id) FROM member_review_decisions "
                        + "WHERE application_id = ? AND actor_type = ? AND decision = ?",
                Integer.class,
                applicationId, ACTOR_MODERATOR, decision.name());
        return count == null ? 0 : count;
    }

    private int activateApplication(LockedApplication app, String generatedPassword) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO members "
                            + "(u_Id, pwd, f_name, l_name, dob, email_Id, enr_No, gender, b_Id, p_Id, acc_type, account_status) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 'ACTIVE')",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, app.emailId());
            ps.setString(2, generatedPassword);
            ps.setString(3, app.firstName());
            ps.setString(4, app.lastName());
            ps.setTimestamp(5, app.dob());
            ps.setString(6, app.emailId());
            ps.setString(7, app.enrollmentNo());
            ps.setString(8, app.gender());
            ps.setInt(9, app.branchId());
            ps.setInt(10, app.passoutYearId());
            return ps;
        }, keyHolder);
        Number generatedId = keyHolder.getKey();
        if (generatedId == null) {
            throw new IllegalStateException("Could not read generated member id for application " + app.applicationId());
        }
        int memberId = generatedId.intValue();
        jdbc.update("INSERT INTO edu_details (m_Id, d_Id) VALUES (?, 4)", memberId);
        jdbc.update("INSERT INTO edu_details (m_Id, d_Id) VALUES (?, 3)", memberId);
        jdbc.update("INSERT INTO proff_details (m_Id) VALUES (?)", memberId);
        jdbc.update("UPDATE tempuserdata SET application_status = 'ACTIVE' WHERE tempUID = ?", app.applicationId());
        return memberId;
    }

    private void writeAudit(String actorType, Long actorId, String targetType, int targetId,
                            String action, String priorState, String newState, String reason) {
        jdbc.update(
                "INSERT INTO governance_audit_events "
                        + "(actor_type, actor_id, target_type, target_id, action, prior_state, new_state, reason) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                actorType, actorId, targetType, targetId, action, priorState, newState, reason);
    }

    private List<PendingApplication> loadApplications(String whereClause) {
        return jdbc.query(
                "SELECT t.tempUID, t.enr_no, t.f_name, t.l_name, t.gender, t.dob, t.email_Id, "
                        + "t.b_id, b.Branch_Name, t.p_id, p.Passout_yr, t.application_status "
                        + "FROM tempuserdata t "
                        + "LEFT JOIN branch b ON t.b_id = b.b_Id "
                        + "LEFT JOIN passout_year p ON t.p_id = p.p_Id "
                        + whereClause + " ORDER BY t.tempUID ASC",
                (rs, rowNum) -> {
                    int appId = rs.getInt("tempUID");
                    List<ReviewDecisionRecord> decisions = loadDecisions(appId);
                    int approvals = (int) decisions.stream()
                            .filter(d -> ACTOR_MODERATOR.equals(d.actorType()) && d.decision() == ReviewDecision.APPROVE)
                            .map(ReviewDecisionRecord::actorId)
                            .distinct()
                            .count();
                    int rejections = (int) decisions.stream()
                            .filter(d -> ACTOR_MODERATOR.equals(d.actorType()) && d.decision() == ReviewDecision.REJECT)
                            .map(ReviewDecisionRecord::actorId)
                            .distinct()
                            .count();
                    return new PendingApplication(
                            appId,
                            rs.getString("enr_no"),
                            rs.getString("f_name"),
                            rs.getString("l_name"),
                            rs.getString("gender"),
                            rs.getTimestamp("dob"),
                            rs.getString("email_Id"),
                            rs.getInt("b_id"),
                            rs.getString("Branch_Name"),
                            rs.getInt("p_id"),
                            rs.getString("Passout_yr"),
                            AccountStatus.valueOf(rs.getString("application_status")),
                            approvals,
                            rejections,
                            decisions);
                });
    }

    private List<ReviewDecisionRecord> loadDecisions(int applicationId) {
        return jdbc.query(
                "SELECT id, application_id, actor_type, actor_id, decision, reason, created_at "
                        + "FROM member_review_decisions WHERE application_id = ? ORDER BY created_at ASC, id ASC",
                (rs, rowNum) -> new ReviewDecisionRecord(
                        rs.getLong("id"),
                        rs.getInt("application_id"),
                        rs.getString("actor_type"),
                        rs.getLong("actor_id"),
                        ReviewDecision.valueOf(rs.getString("decision")),
                        rs.getString("reason"),
                        rs.getTimestamp("created_at")),
                applicationId);
    }

    private boolean isSelfVote(ModeratorIdentity moderator, LockedApplication app) {
        return equalsIgnoreCase(moderator.emailId(), app.emailId())
                || equalsIgnoreCase(moderator.enrollmentNo(), app.enrollmentNo());
    }

    private boolean equalsIgnoreCase(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        String left = a.trim();
        String right = b.trim();
        return !left.isEmpty() && left.toLowerCase(Locale.ROOT).equals(right.toLowerCase(Locale.ROOT));
    }

    private String normalizeReason(String rawReason, boolean required) {
        String trimmed = rawReason == null ? null : rawReason.trim();
        if (trimmed == null || trimmed.isEmpty()) {
            if (required) {
                throw new GovernanceException(GovernanceException.Kind.BAD_REQUEST,
                        "A reason is required for this decision.");
            }
            return null;
        }
        if (trimmed.length() > 500) {
            throw new GovernanceException(GovernanceException.Kind.BAD_REQUEST,
                    "Reason must be 500 characters or fewer.");
        }
        return trimmed;
    }

    private String generatePassword() {
        char[] password = new char[GENERATED_PASSWORD_LENGTH];
        for (int i = 0; i < password.length; i++) {
            password[i] = PASSWORD_ALPHABET[random.nextInt(PASSWORD_ALPHABET.length)];
        }
        return new String(password);
    }

    private record ModeratorIdentity(int memberId, String emailId, String enrollmentNo) {
    }

    private record LockedApplication(
            int applicationId,
            String enrollmentNo,
            String firstName,
            String lastName,
            String gender,
            Timestamp dob,
            String emailId,
            int passoutYearId,
            int branchId,
            int emailVerify,
            String applicationStatus
    ) {
    }
}
