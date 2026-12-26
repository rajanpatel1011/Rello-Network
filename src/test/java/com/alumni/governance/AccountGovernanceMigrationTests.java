package com.alumni.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/**
 * Runs migration 004 and its rollback on a real MySQL or MariaDB server.
 * DESTRUCTIVE: point MIGRATION_TEST_DB_URL at an empty, disposable database.
 */
@EnabledIfEnvironmentVariable(named = "MIGRATION_TEST_DB_URL", matches = ".+")
class AccountGovernanceMigrationTests {

    @Test
    void migratesRepeatablyAndRollsBack() throws SQLException {
        try (Connection db = DriverManager.getConnection(System.getenv("MIGRATION_TEST_DB_URL"),
                System.getenv("MIGRATION_TEST_DB_USERNAME"), System.getenv("MIGRATION_TEST_DB_PASSWORD"));
                Statement sql = db.createStatement()) {
            // Fails if members already exists, which protects a populated database.
            sql.execute("CREATE TABLE members (m_Id INT UNSIGNED NOT NULL PRIMARY KEY, acc_type INT UNSIGNED)");
            sql.execute("INSERT INTO members VALUES (1, NULL), (2, 0), (3, 1), (4, 2)");

            run(db, "004-account-governance.sql");
            sql.execute("UPDATE members SET account_status = 'REMOVED' WHERE m_Id = 2");
            sql.execute("UPDATE moderator_role_assignments SET status = 'REVOKED' WHERE member_id = 3");
            run(db, "004-account-governance.sql");

            assertEquals(List.of("ACTIVE", "REMOVED", "ACTIVE", "INACTIVE"),
                    column(sql, "SELECT account_status FROM members ORDER BY m_Id"));
            assertEquals(List.of("3 REVOKED"),
                    column(sql, "SELECT CONCAT(member_id, ' ', status) FROM moderator_role_assignments"));
            assertThrows(SQLException.class,
                    () -> sql.execute("UPDATE members SET account_status = 'VERIFIED' WHERE m_Id = 1"));

            String pending = "INSERT INTO moderator_appointment_requests (member_id, status) "
                    + "VALUES (1, 'PENDING_ADMIN_REVIEW')";
            sql.execute(pending);
            assertThrows(SQLException.class, () -> sql.execute(pending));

            run(db, "004-account-governance-rollback.sql");
            run(db, "004-account-governance-rollback.sql");
            assertEquals(List.of("members"), column(sql,
                    "SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE()"));
            assertEquals(List.of("m_Id", "acc_type"), column(sql,
                    "SELECT column_name FROM information_schema.columns WHERE table_schema = DATABASE() "
                            + "ORDER BY ordinal_position"));
            assertEquals(List.of("1", "2", "3", "4"), column(sql, "SELECT m_Id FROM members ORDER BY m_Id"));

            run(db, "004-account-governance.sql");
            run(db, "004-account-governance-rollback.sql");
            sql.execute("DROP TABLE members");
        }
    }

    private void run(Connection db, String script) {
        ScriptUtils.executeSqlScript(db, new FileSystemResource("database/migrations/" + script));
    }

    private List<String> column(Statement sql, String query) throws SQLException {
        List<String> values = new ArrayList<>();
        try (ResultSet rows = sql.executeQuery(query)) {
            while (rows.next()) {
                values.add(rows.getString(1));
            }
        }
        return values;
    }
}
