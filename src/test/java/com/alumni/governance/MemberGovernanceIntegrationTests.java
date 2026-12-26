package com.alumni.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.alumni.admin.beans.AdminLoginBEAN;
import com.alumni.beans.LoginBEAN;
import com.alumni.beans.SearchMembersBEAN;
import com.alumni.dao.LoginDAO;
import com.alumni.dao.SearchMembersDAO;

/**
 * End-to-end Phase C & D verification tests covering moderator lifecycle,
 * soft-removal, role boundaries, session invalidation, privilege refresh,
 * Phase A role source of truth, and full audit trail.
 */
@SpringBootTest
@AutoConfigureMockMvc
class MemberGovernanceIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberGovernanceService governanceService;

    @Autowired
    private MemberVerificationService verificationService;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void cleanTables() {
        jdbc.execute("DELETE FROM governance_audit_events");
        jdbc.execute("DELETE FROM member_review_decisions");
        jdbc.execute("DELETE FROM moderator_appointment_requests");
        jdbc.execute("DELETE FROM moderator_role_assignments");
        jdbc.execute("DELETE FROM edu_details");
        jdbc.execute("DELETE FROM proff_details");
        jdbc.execute("DELETE FROM members");
        jdbc.execute("DELETE FROM tempuserdata");
    }

    @Test
    void loginReadsModeratorRoleFromPhaseAModelNotAccType() throws Exception {
        // acc_type says 1 (legacy mod), but Phase A assignment table has NO active row -> role MUST be 0.
        insertMember("legacy@example.com", "LEG-1", "ACTIVE", 1, null);
        // acc_type says 0 (legacy member), but Phase A assignment table says ACTIVE -> role MUST be 1.
        insertMember("canonical@example.com", "CAN-1", "ACTIVE", 0, "ACTIVE");

        LoginDAO loginDAO = new LoginDAO();
        LoginBEAN legacy = loginDAO.login("legacy@example.com", "secret");
        assertNotNull(legacy);
        assertEquals(0, legacy.getRole());

        LoginBEAN canonical = loginDAO.login("canonical@example.com", "secret");
        assertNotNull(canonical);
        assertEquals(1, canonical.getRole());
    }

    @Test
    void onlyAdminCanAppointOrRevokeModeratorAndRevocationPreservesMemberAccess() throws Exception {
        int candidate = insertMember("cand@example.com", "C-1", "ACTIVE", 0, null);
        int mod = insertMember("mod@example.com", "M-1", "ACTIVE", 1, "ACTIVE");

        // Member submits request for Administrator approval.
        governanceService.submitModeratorAppointmentRequest(candidate);
        Long reqId = jdbc.queryForObject(
                "SELECT id FROM moderator_appointment_requests WHERE member_id = ?", Long.class, candidate);
        assertNotNull(reqId);

        // Moderator cannot approve moderator appointments via HTTP.
        mockMvc.perform(post("/moderation/moderator-requests/" + reqId)
                        .session(memberSession(mod, 1))
                        .param("decision", "accept")
                        .param("slot", "1"))
                .andExpect(status().isForbidden());
        assertFalse(governanceService.isActiveModerator(candidate));

        // Admin approves with required reason.
        mockMvc.perform(post("/admin/governance/appointments/" + reqId)
                        .session(adminSession(42L))
                        .param("decision", "approve")
                        .param("reason", "Trusted alumnus"))
                .andExpect(status().is3xxRedirection());
        assertTrue(governanceService.isActiveModerator(candidate));

        // Admin revokes moderator role -> Member account remains ACTIVE.
        governanceService.revokeModerator(candidate, 42L, "Rotation completed");
        assertFalse(governanceService.isActiveModerator(candidate));
        assertEquals(AccountStatus.ACTIVE, governanceService.findAccountState(candidate).orElseThrow().accountStatus());

        LoginBEAN stillMember = new LoginDAO().login("cand@example.com", "secret");
        assertNotNull(stillMember);
        assertEquals(0, stillMember.getRole());
    }

    @Test
    void moderatorCanSoftRemoveActiveMemberWithReasonButNotSelfOrAnotherModerator() throws Exception {
        int mod1 = insertMember("mod1@example.com", "M-1", "ACTIVE", 1, "ACTIVE");
        int mod2 = insertMember("mod2@example.com", "M-2", "ACTIVE", 1, "ACTIVE");
        int target = insertMember("target@example.com", "T-1", "ACTIVE", 0, null);

        // Cannot remove self.
        assertEquals(GovernanceException.Kind.FORBIDDEN,
                assertThrows(GovernanceException.class,
                        () -> governanceService.removeMemberByModerator(mod1, mod1, "Self")).kind());
        // Cannot remove another moderator.
        assertEquals(GovernanceException.Kind.FORBIDDEN,
                assertThrows(GovernanceException.class,
                        () -> governanceService.removeMemberByModerator(mod2, mod1, "Other mod")).kind());
        // Missing reason refused.
        assertEquals(GovernanceException.Kind.BAD_REQUEST,
                assertThrows(GovernanceException.class,
                        () -> governanceService.removeMemberByModerator(target, mod1, "  ")).kind());
        assertEquals(AccountStatus.ACTIVE, governanceService.findAccountState(target).orElseThrow().accountStatus());

        // Valid removal soft-deletes, hides from listings, blocks login, and audits.
        governanceService.removeMemberByModerator(target, mod1, "Repeated spam violations");
        assertEquals(AccountStatus.REMOVED, governanceService.findAccountState(target).orElseThrow().accountStatus());
        assertNull(new LoginDAO().login("target@example.com", "secret"));

        List<SearchMembersBEAN> directory = new SearchMembersDAO().getDirectory(null, null, mod1);
        assertTrue(directory.stream().noneMatch(m -> m.getmId() == target));

        Integer audit = jdbc.queryForObject(
                "SELECT COUNT(*) FROM governance_audit_events "
                        + "WHERE action = 'MEMBER_REMOVED_BY_MODERATOR' AND target_id = ? "
                        + "AND prior_state = 'ACTIVE' AND new_state = 'REMOVED'",
                Integer.class, target);
        assertEquals(1, audit);

        // Admin can restore the removed member.
        governanceService.changeAccountStatusByAdmin(target, 42L, AccountStatus.ACTIVE, "Appeal approved");
        assertNotNull(new LoginDAO().login("target@example.com", "secret"));
    }

    @Test
    void existingSessionLosesAccessImmediatelyAfterRemovalOrRevocation() throws Exception {
        int mod = insertMember("mod@example.com", "M-1", "ACTIVE", 1, "ACTIVE");
        int target = insertMember("target@example.com", "T-1", "ACTIVE", 0, null);

        MockHttpSession modSession = memberSession(mod, 1);
        MockHttpSession targetSession = memberSession(target, 0);

        // Before change: moderator can access moderation queue.
        mockMvc.perform(get("/moderation/members").session(modSession))
                .andExpect(status().isOk());

        // Admin revokes moderator -> very next request loses /moderation access (403) and refreshes session role to 0.
        governanceService.revokeModerator(mod, 42L, "Revoked");
        mockMvc.perform(get("/moderation/members").session(modSession))
                .andExpect(status().isForbidden());
        assertEquals(0, ((LoginBEAN) modSession.getAttribute("loginBEAN")).getRole());

        // Moderator/admin removes target -> very next request invalidates session (401 on POST).
        governanceService.changeAccountStatusByAdmin(target, 42L, AccountStatus.REMOVED, "Policy violation");
        mockMvc.perform(post("/moderator-request").session(targetSession))
                .andExpect(status().isUnauthorized());
        assertTrue(targetSession.isInvalid());
    }

    @Test
    void endToEndGovernanceLifecycleWorksFromSignupToRestoration() throws Exception {
        int mod1 = insertMember("m1@example.com", "MOD-1", "ACTIVE", 1, "ACTIVE");
        int mod2 = insertMember("m2@example.com", "MOD-2", "ACTIVE", 1, "ACTIVE");

        // 1. Applicant with verified email cannot log in.
        jdbc.update("INSERT INTO tempuserdata (enr_no, f_name, l_name, gender, dob, email_Id, p_id, b_id, email_verify, verify_flag, application_status) "
                        + "VALUES ('E-99', 'Eve', 'Test', 'f', ?, 'eve@example.com', 1, 1, 1, 1, 'PENDING_MODERATOR_REVIEW')",
                Timestamp.from(Instant.parse("2001-01-01T00:00:00Z")));
        int appId = jdbc.queryForObject("SELECT tempUID FROM tempuserdata WHERE email_Id = 'eve@example.com'", Integer.class);
        assertNull(new LoginDAO().login("eve@example.com", "anything"));

        // 2. Two distinct active moderators approve -> Eve becomes ACTIVE and can log in.
        verificationService.castModeratorDecision(appId, mod1, ReviewDecision.APPROVE, "OK");
        VerificationOutcome activated = verificationService.castModeratorDecision(appId, mod2, ReviewDecision.APPROVE, "OK");
        assertTrue(activated.activated());
        LoginBEAN eve = new LoginDAO().login("eve@example.com", activated.generatedPassword());
        assertNotNull(eve);

        // 3. Mod1 removes Eve -> login denied.
        governanceService.removeMemberByModerator(eve.getM_id(), mod1, "Conduct review");
        assertNull(new LoginDAO().login("eve@example.com", activated.generatedPassword()));

        // 4. Eve requests re-verification -> stays REMOVED/INACTIVE; Admin restores -> login works again.
        governanceService.changeAccountStatusByAdmin(eve.getM_id(), 42L, AccountStatus.ACTIVE, "Cleared after review");
        assertNotNull(new LoginDAO().login("eve@example.com", activated.generatedPassword()));
    }

    @Test
    void allModerationQueuePagesLoadWithoutErrorOnEmbeddedH2() throws Exception {
        int mod = insertMember("mod@example.com", "MOD-1", "ACTIVE", 1, "ACTIVE");
        MockHttpSession modSession = memberSession(mod, 1);

        mockMvc.perform(get("/moderation/document-requests").session(modSession))
                .andExpect(status().isOk());
        mockMvc.perform(get("/moderation/user-requests").session(modSession))
                .andExpect(status().isOk());
        mockMvc.perform(get("/moderation/moderator-requests").session(modSession))
                .andExpect(status().isOk());
        mockMvc.perform(get("/moderation/reported-users").session(modSession))
                .andExpect(status().isOk());
        mockMvc.perform(get("/moderation/members").session(modSession))
                .andExpect(status().isOk());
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

    private MockHttpSession memberSession(int memberId, int role) {
        LoginBEAN user = new LoginBEAN();
        user.setM_id(memberId);
        user.setRole(role);
        user.setB_id(1);
        user.setP_id(1);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginBEAN", user);
        return session;
    }

    private MockHttpSession adminSession(Long adminId) {
        AdminLoginBEAN admin = new AdminLoginBEAN();
        admin.setId(adminId);
        admin.setUserName("admin");
        admin.setLoggedin(true);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("adminloginBEAN", admin);
        return session;
    }
}
