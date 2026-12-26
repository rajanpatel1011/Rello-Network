package com.alumni.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.alumni.beans.LoginBEAN;
import com.alumni.beans.SearchMembersBEAN;
import com.alumni.dao.LoginDAO;
import com.alumni.dao.SearchMembersDAO;

/** End-to-end embedded H2 tests for Phase B two-moderator member verification. */
@SpringBootTest
class MemberVerificationIntegrationTests {

    @Autowired
    private MemberVerificationService verificationService;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void cleanGovernanceTables() {
        jdbc.execute("DELETE FROM governance_audit_events");
        jdbc.execute("DELETE FROM member_review_decisions");
        jdbc.execute("DELETE FROM moderator_role_assignments");
        jdbc.execute("DELETE FROM edu_details");
        jdbc.execute("DELETE FROM proff_details");
        jdbc.execute("DELETE FROM members");
        jdbc.execute("DELETE FROM tempuserdata");
    }

    @Test
    void verifiedEmailAloneDoesNotActivateOrAllowLogin() throws Exception {
        int appId = insertApplication("ENR-1", "alice@example.com", 1, "PENDING_MODERATOR_REVIEW");

        assertEquals(0, memberCount("alice@example.com"));
        LoginDAO loginDAO = new LoginDAO();
        assertNull(loginDAO.login("alice@example.com", "any-password"));
        assertEquals("PENDING_MODERATOR_REVIEW", appStatus(appId));
    }

    @Test
    void oneApprovalDoesNotActivateButTwoDistinctActiveModeratorsDo() throws Exception {
        int mod1 = insertMember("mod1@example.com", "MOD-1", "ACTIVE", 1, "ACTIVE");
        int mod2 = insertMember("mod2@example.com", "MOD-2", "ACTIVE", 1, "ACTIVE");
        int appId = insertApplication("ENR-2", "bob@example.com", 1, "PENDING_MODERATOR_REVIEW");

        VerificationOutcome first = verificationService.castModeratorDecision(
                appId, mod1, ReviewDecision.APPROVE, "Looks valid");
        assertEquals(AccountStatus.PENDING_MODERATOR_REVIEW, first.resultingStatus());
        assertFalse(first.activated());
        assertEquals(0, memberCount("bob@example.com"));
        assertEquals(1, first.approvals());

        VerificationOutcome second = verificationService.castModeratorDecision(
                appId, mod2, ReviewDecision.APPROVE, "Confirmed");
        assertEquals(AccountStatus.ACTIVE, second.resultingStatus());
        assertTrue(second.activated());
        assertNotNull(second.memberId());
        assertNotNull(second.generatedPassword());
        assertEquals(1, memberCount("bob@example.com"));
        assertEquals("ACTIVE", memberStatus(second.memberId()));
        assertEquals("ACTIVE", appStatus(appId));

        LoginDAO loginDAO = new LoginDAO();
        LoginBEAN loggedIn = loginDAO.login("bob@example.com", second.generatedPassword());
        assertNotNull(loggedIn);
        assertEquals(second.memberId(), loggedIn.getM_id());
        assertEquals(0, loggedIn.getRole());

        // Password must never appear in audit logs.
        Integer leaked = jdbc.queryForObject(
                "SELECT COUNT(*) FROM governance_audit_events WHERE reason LIKE ?",
                Integer.class,
                "%" + second.generatedPassword() + "%");
        assertEquals(0, leaked);
    }

    @Test
    void twoRejectionsLeaveApplicantInactiveWithoutCreatingMember() {
        int mod1 = insertMember("mod1@example.com", "MOD-1", "ACTIVE", 1, "ACTIVE");
        int mod2 = insertMember("mod2@example.com", "MOD-2", "ACTIVE", 1, "ACTIVE");
        int appId = insertApplication("ENR-3", "carol@example.com", 1, "PENDING_MODERATOR_REVIEW");

        VerificationOutcome first = verificationService.castModeratorDecision(
                appId, mod1, ReviewDecision.REJECT, "Unknown enrollment");
        assertEquals(AccountStatus.PENDING_MODERATOR_REVIEW, first.resultingStatus());

        VerificationOutcome second = verificationService.castModeratorDecision(
                appId, mod2, ReviewDecision.REJECT, "Not found");
        assertEquals(AccountStatus.INACTIVE, second.resultingStatus());
        assertFalse(second.activated());
        assertEquals(0, memberCount("carol@example.com"));
        assertEquals("INACTIVE", appStatus(appId));
    }

    @Test
    void mixedDecisionsRemainPendingUntilAnotherModeratorResolves() {
        int mod1 = insertMember("mod1@example.com", "MOD-1", "ACTIVE", 1, "ACTIVE");
        int mod2 = insertMember("mod2@example.com", "MOD-2", "ACTIVE", 1, "ACTIVE");
        int mod3 = insertMember("mod3@example.com", "MOD-3", "ACTIVE", 1, "ACTIVE");
        int appId = insertApplication("ENR-4", "dave@example.com", 1, "PENDING_MODERATOR_REVIEW");

        verificationService.castModeratorDecision(appId, mod1, ReviewDecision.APPROVE, null);
        VerificationOutcome mixed = verificationService.castModeratorDecision(
                appId, mod2, ReviewDecision.REJECT, "Need confirmation");
        assertEquals(AccountStatus.PENDING_MODERATOR_REVIEW, mixed.resultingStatus());
        assertEquals(1, mixed.approvals());
        assertEquals(1, mixed.rejections());
        assertEquals(0, memberCount("dave@example.com"));

        VerificationOutcome resolved = verificationService.castModeratorDecision(
                appId, mod3, ReviewDecision.APPROVE, "Verified with department");
        assertEquals(AccountStatus.ACTIVE, resolved.resultingStatus());
        assertTrue(resolved.activated());
        assertEquals(1, memberCount("dave@example.com"));
    }

    @Test
    void duplicateSelfAndInactiveOrRevokedModeratorVotesAreRefusedWithoutMutation() {
        int activeMod = insertMember("mod1@example.com", "MOD-1", "ACTIVE", 1, "ACTIVE");
        int inactiveMod = insertMember("mod2@example.com", "MOD-2", "INACTIVE", 1, "ACTIVE");
        int revokedMod = insertMember("mod3@example.com", "MOD-3", "ACTIVE", 1, "REVOKED");
        int selfMod = insertMember("self@example.com", "ENR-SELF", "ACTIVE", 1, "ACTIVE");
        int regularMember = insertMember("mem@example.com", "MEM-1", "ACTIVE", 0, null);
        int appId = insertApplication("ENR-SELF", "self@example.com", 1, "PENDING_MODERATOR_REVIEW");

        // Self vote
        GovernanceException selfEx = assertThrows(GovernanceException.class,
                () -> verificationService.castModeratorDecision(appId, selfMod, ReviewDecision.APPROVE, null));
        assertEquals(GovernanceException.Kind.FORBIDDEN, selfEx.kind());

        // Inactive moderator
        GovernanceException inactiveEx = assertThrows(GovernanceException.class,
                () -> verificationService.castModeratorDecision(appId, inactiveMod, ReviewDecision.APPROVE, null));
        assertEquals(GovernanceException.Kind.FORBIDDEN, inactiveEx.kind());

        // Revoked moderator
        GovernanceException revokedEx = assertThrows(GovernanceException.class,
                () -> verificationService.castModeratorDecision(appId, revokedMod, ReviewDecision.APPROVE, null));
        assertEquals(GovernanceException.Kind.FORBIDDEN, revokedEx.kind());

        // Regular member
        GovernanceException memberEx = assertThrows(GovernanceException.class,
                () -> verificationService.castModeratorDecision(appId, regularMember, ReviewDecision.APPROVE, null));
        assertEquals(GovernanceException.Kind.FORBIDDEN, memberEx.kind());

        assertEquals(0, decisionCount(appId));
        assertEquals(0, auditCount());

        // Valid vote followed by duplicate vote
        verificationService.castModeratorDecision(appId, activeMod, ReviewDecision.APPROVE, null);
        GovernanceException dupEx = assertThrows(GovernanceException.class,
                () -> verificationService.castModeratorDecision(appId, activeMod, ReviewDecision.REJECT, null));
        assertEquals(GovernanceException.Kind.CONFLICT, dupEx.kind());

        assertEquals(1, decisionCount(appId));
        assertEquals(1, auditCount());
    }

    @Test
    void concurrentFinalVotesCreateExactlyOneMemberAccount() throws Exception {
        int mod1 = insertMember("mod1@example.com", "MOD-1", "ACTIVE", 1, "ACTIVE");
        int mod2 = insertMember("mod2@example.com", "MOD-2", "ACTIVE", 1, "ACTIVE");
        int mod3 = insertMember("mod3@example.com", "MOD-3", "ACTIVE", 1, "ACTIVE");
        int appId = insertApplication("ENR-CONC", "conc@example.com", 1, "PENDING_MODERATOR_REVIEW");

        verificationService.castModeratorDecision(appId, mod1, ReviewDecision.APPROVE, null);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Object> f1 = executor.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                try {
                    return verificationService.castModeratorDecision(appId, mod2, ReviewDecision.APPROVE, null);
                } catch (GovernanceException ex) {
                    return ex;
                }
            });
            Future<Object> f2 = executor.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                try {
                    return verificationService.castModeratorDecision(appId, mod3, ReviewDecision.APPROVE, null);
                } catch (GovernanceException ex) {
                    return ex;
                }
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            Object r1 = f1.get(10, TimeUnit.SECONDS);
            Object r2 = f2.get(10, TimeUnit.SECONDS);

            int successes = (r1 instanceof VerificationOutcome ? 1 : 0) + (r2 instanceof VerificationOutcome ? 1 : 0);
            int conflicts = (r1 instanceof GovernanceException ge && ge.kind() == GovernanceException.Kind.CONFLICT ? 1 : 0)
                    + (r2 instanceof GovernanceException ge && ge.kind() == GovernanceException.Kind.CONFLICT ? 1 : 0);

            assertEquals(1, successes);
            assertEquals(1, conflicts);
            assertEquals(1, memberCount("conc@example.com"));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void forcedFailureDuringActivationRollsBackApprovalAndMemberCreation() {
        int mod1 = insertMember("mod1@example.com", "MOD-1", "ACTIVE", 1, "ACTIVE");
        int mod2 = insertMember("mod2@example.com", "MOD-2", "ACTIVE", 1, "ACTIVE");
        int appId = insertApplication("ENR-FAIL", "fail@example.com", 1, "PENDING_MODERATOR_REVIEW");

        verificationService.castModeratorDecision(appId, mod1, ReviewDecision.APPROVE, null);

        // Install a temporary constraint that forces the proff_details insert to fail during activation.
        jdbc.execute("ALTER TABLE proff_details ADD CONSTRAINT chk_force_fail CHECK (m_Id < 0)");
        try {
            assertThrows(RuntimeException.class,
                    () -> verificationService.castModeratorDecision(appId, mod2, ReviewDecision.APPROVE, null));
        } finally {
            jdbc.execute("ALTER TABLE proff_details DROP CONSTRAINT chk_force_fail");
        }

        assertEquals(0, memberCount("fail@example.com"));
        assertEquals(1, decisionCount(appId));
        assertEquals("PENDING_MODERATOR_REVIEW", appStatus(appId));
    }

    @Test
    void adminOverrideRequiresReasonPreservesVotesAndAudits() {
        int mod1 = insertMember("mod1@example.com", "MOD-1", "ACTIVE", 1, "ACTIVE");
        int appId = insertApplication("ENR-OVR", "ovr@example.com", 1, "PENDING_MODERATOR_REVIEW");
        verificationService.castModeratorDecision(appId, mod1, ReviewDecision.REJECT, "Initial concern");

        GovernanceException noReason = assertThrows(GovernanceException.class,
                () -> verificationService.adminOverride(appId, 10L, ReviewDecision.APPROVE, "   "));
        assertEquals(GovernanceException.Kind.BAD_REQUEST, noReason.kind());
        assertEquals(1, decisionCount(appId));
        assertEquals(0, memberCount("ovr@example.com"));

        VerificationOutcome outcome = verificationService.adminOverride(
                appId, 10L, ReviewDecision.APPROVE, "Verified manually with registrar");
        assertTrue(outcome.activated());
        assertEquals(AccountStatus.ACTIVE, outcome.resultingStatus());
        assertEquals(1, memberCount("ovr@example.com"));
        // Original moderator vote MUST be preserved alongside the admin override.
        assertEquals(2, decisionCount(appId));
        Integer adminAudit = jdbc.queryForObject(
                "SELECT COUNT(*) FROM governance_audit_events "
                        + "WHERE actor_type = 'ADMINISTRATOR' AND action = 'ADMIN_OVERRIDE_APPROVE' "
                        + "AND target_id = ? AND reason = ?",
                Integer.class, appId, "Verified manually with registrar");
        assertEquals(1, adminAudit);
    }

    @Test
    void inactiveAndRemovedMembersCannotLoginOrAppearInListingsAndCanReverify() throws Exception {
        int viewer = insertMember("viewer@example.com", "VIEW-1", "ACTIVE", 0, null);
        int activePeer = insertMember("peer@example.com", "PEER-1", "ACTIVE", 0, null);
        insertMember("inactive@example.com", "INACT-1", "INACTIVE", 0, null);
        insertMember("removed@example.com", "REM-1", "REMOVED", 0, null);

        LoginDAO loginDAO = new LoginDAO();
        assertNotNull(loginDAO.login("peer@example.com", "secret"));
        assertNull(loginDAO.login("inactive@example.com", "secret"));
        assertNull(loginDAO.login("removed@example.com", "secret"));

        SearchMembersDAO searchDAO = new SearchMembersDAO();
        List<SearchMembersBEAN> directory = searchDAO.getDirectory(null, null, viewer);
        assertEquals(1, directory.size());
        assertEquals(activePeer, directory.get(0).getmId());

        List<SearchMembersBEAN> searched = searchDAO.getSearchMembers("", "1", 1, 1, viewer);
        assertEquals(1, searched.size());
        assertEquals(activePeer, searched.get(0).getmId());

        // Re-verification request creates audit record without reactivating.
        assertTrue(verificationService.requestReverification("inactive@example.com", "Please restore access"));
        Integer reverified = jdbc.queryForObject(
                "SELECT COUNT(*) FROM governance_audit_events "
                        + "WHERE action = 'REVERIFICATION_REQUESTED' AND target_type = 'MEMBER'",
                Integer.class);
        assertEquals(1, reverified);
        assertNull(loginDAO.login("inactive@example.com", "secret"));
    }

    private int insertMember(String email, String enrollmentNo, String accountStatus,
                             int accType, String moderatorRoleStatus) {
        jdbc.update("INSERT INTO members (u_Id, pwd, f_name, l_name, dob, email_Id, enr_No, gender, b_Id, p_Id, acc_type, account_status) "
                        + "VALUES (?, 'secret', 'Test', 'User', ?, ?, ?, 'm', 1, 1, ?, ?)",
                email, Timestamp.from(Instant.parse("2000-01-01T00:00:00Z")), email, enrollmentNo, accType, accountStatus);
        int memberId = jdbc.queryForObject("SELECT m_Id FROM members WHERE u_Id = ?", Integer.class, email);
        if (moderatorRoleStatus != null) {
            jdbc.update("INSERT INTO moderator_role_assignments (member_id, status) VALUES (?, ?)",
                    memberId, moderatorRoleStatus);
        }
        return memberId;
    }

    private int insertApplication(String enrollmentNo, String email, int emailVerify, String status) {
        jdbc.update("INSERT INTO tempuserdata (enr_no, f_name, l_name, gender, dob, email_Id, p_id, b_id, email_verify, verify_flag, application_status) "
                        + "VALUES (?, 'App', 'User', 'm', ?, ?, 1, 1, ?, ?, ?)",
                enrollmentNo, Timestamp.from(Instant.parse("2000-01-01T00:00:00Z")),
                email, emailVerify, emailVerify, status);
        return jdbc.queryForObject("SELECT tempUID FROM tempuserdata WHERE email_Id = ?", Integer.class, email);
    }

    private int memberCount(String email) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM members WHERE email_Id = ?", Integer.class, email);
        return count == null ? 0 : count;
    }

    private String memberStatus(int memberId) {
        return jdbc.queryForObject("SELECT account_status FROM members WHERE m_Id = ?", String.class, memberId);
    }

    private String appStatus(int appId) {
        return jdbc.queryForObject("SELECT application_status FROM tempuserdata WHERE tempUID = ?", String.class, appId);
    }

    private int decisionCount(int appId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM member_review_decisions WHERE application_id = ?", Integer.class, appId);
        return count == null ? 0 : count;
    }

    private int auditCount() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM governance_audit_events", Integer.class);
        return count == null ? 0 : count;
    }
}
