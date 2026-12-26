package com.alumni.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;


/** Embedded H2 schema constraints and the portable backfill statements of migration 004. */
@SpringBootTest
@Transactional
class GovernanceSchemaTests {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void newMembersDefaultToActiveAndUnknownStatusesAreRejected() {
        jdbc.update("INSERT INTO members (m_Id, acc_type) VALUES (9001, 0)");
        assertEquals("ACTIVE", status(9001));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("UPDATE members SET account_status = 'VERIFIED' WHERE m_Id = 9001"));
    }

    @Test
    void invalidRoleStatesAreRejected() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "INSERT INTO moderator_role_assignments (member_id, status) VALUES (9001, 'PENDING')"));
    }

    @Test
    void reviewerDecidesOncePerApplicationAndOverrideNeedsReason() {
        String insert = "INSERT INTO member_review_decisions "
                + "(application_id, actor_type, actor_id, decision, reason) VALUES (?, ?, ?, ?, ?)";
        jdbc.update(insert, 1, "MODERATOR", 5, "APPROVE", null);
        // A second moderator and an administrator sharing an id are separate reviewers.
        jdbc.update(insert, 1, "MODERATOR", 6, "REJECT", null);
        jdbc.update(insert, 1, "ADMINISTRATOR", 5, "APPROVE", "Verified in person");

        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update(insert, 1, "MODERATOR", 5, "REJECT", null));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update(insert, 2, "ADMINISTRATOR", 5, "APPROVE", null));
    }

    @Test
    void onlyOnePendingAppointmentAndDecisionsMustBeAttributed() {
        String pending = "INSERT INTO moderator_appointment_requests (member_id, status) "
                + "VALUES (9001, 'PENDING_ADMIN_REVIEW')";
        jdbc.update(pending);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(pending));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "UPDATE moderator_appointment_requests SET status = 'APPROVED' WHERE member_id = 9001"));

        jdbc.update("UPDATE moderator_appointment_requests SET status = 'REJECTED', "
                + "decided_by_admin_id = 1, decided_at = CURRENT_TIMESTAMP, reason = 'Too new' "
                + "WHERE member_id = 9001");
        jdbc.update(pending);
    }

    @Test
    void backfillMapsLegacyAccountsAndIsRepeatable() throws Exception {
        jdbc.execute("ALTER TABLE members ALTER COLUMN account_status DROP NOT NULL");
        Integer[] accTypes = {null, 0, 1, 2, 1};
        for (int i = 0; i < accTypes.length; i++) {
            jdbc.update("INSERT INTO members (m_Id, acc_type, account_status) VALUES (?, ?, NULL)",
                    9001 + i, accTypes[i]);
        }
        // Already revoked: a rerun must not grant the role again.
        jdbc.update("INSERT INTO moderator_role_assignments (member_id, status) VALUES (9005, 'REVOKED')");

        runBackfill();
        jdbc.update("UPDATE members SET account_status = 'REMOVED' WHERE m_Id = 9002");
        runBackfill();

        for (int i = 0; i < accTypes.length; i++) {
            if (i != 1) {
                assertEquals(LegacyAccountMapping.memberStatus(accTypes[i]).name(), status(9001 + i));
            }
        }
        assertEquals("REMOVED", status(9002));
        assertEquals(List.of("9003 ACTIVE", "9005 REVOKED"), jdbc.queryForList(
                "SELECT CONCAT(member_id, ' ', status) FROM moderator_role_assignments "
                        + "WHERE member_id >= 9001 ORDER BY member_id", String.class));
    }

    private String status(int memberId) {
        return jdbc.queryForObject("SELECT account_status FROM members WHERE m_Id = ?", String.class, memberId);
    }

    /** H2 cannot run the MySQL DDL guards, so only the data statements are executed. */
    private void runBackfill() throws Exception {
        String script = Files.readString(Path.of("database/migrations/004-account-governance.sql"))
                .replaceAll("(?m)^--.*$", "");
        List<String> backfill = Arrays.stream(script.split(";"))
                .map(String::strip)
                .filter(sql -> sql.startsWith("UPDATE members") || sql.startsWith("INSERT INTO"))
                .toList();
        assertEquals(2, backfill.size());
        backfill.forEach(jdbc::execute);
    }
}
