package com.alumni.config;

import java.sql.Timestamp;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.alumni.admin.entity.AdminAccount;
import com.alumni.admin.repository.AdminAccountRepository;

/**
 * Local UI testing seed runner. Only active with the {@code ui-test} profile
 * ({@code --spring.profiles.active=ui-test}). Never runs in default or test profiles.
 */
@Component
@Profile("ui-test")
public class UiTestDataRunner implements ApplicationRunner {
    private static final Logger logger = LoggerFactory.getLogger(UiTestDataRunner.class);

    private final JdbcTemplate jdbc;
    private final AdminAccountRepository adminAccountRepository;
    private final PasswordEncoder passwordEncoder;

    public UiTestDataRunner(JdbcTemplate jdbc,
                            AdminAccountRepository adminAccountRepository,
                            PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.adminAccountRepository = adminAccountRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (adminAccountRepository.findByUsernameIgnoreCase("admin").isEmpty()) {
            adminAccountRepository.save(new AdminAccount("admin", passwordEncoder.encode("AdminTestPass123!")));
        }

        seedMember("mod1@example.com", "Asha", "Patel", "MOD-001", "ACTIVE", 1, "ACTIVE");
        seedMember("mod2@example.com", "Rohan", "Mehta", "MOD-002", "ACTIVE", 1, "ACTIVE");
        seedMember("alice@example.com", "Alice", "Shah", "MEM-001", "ACTIVE", 0, null);
        seedMember("bob@example.com", "Bob", "Desai", "MEM-002", "ACTIVE", 0, null);
        seedMember("inactive@example.com", "Ian", "Verma", "MEM-003", "INACTIVE", 0, null);
        seedPendingApplication("pending@example.com", "Priya", "Nair", "ENR-101");

        logger.info("============================================================");
        logger.info("Alumni Network UI Test Runner ready (profile: ui-test)");
        logger.info("  URL:             http://localhost:8080");
        logger.info("  Admin login:     http://localhost:8080/admin/login");
        logger.info("    credentials:   admin / AdminTestPass123!");
        logger.info("  Moderator 1:     mod1@example.com / pass123");
        logger.info("  Moderator 2:     mod2@example.com / pass123");
        logger.info("  Active Member:   alice@example.com / pass123");
        logger.info("  Active Member:   bob@example.com / pass123");
        logger.info("  Inactive Member: inactive@example.com / pass123 (login blocked; test /reverify)");
        logger.info("  Pending App:     pending@example.com (ready for 2-mod review or admin override)");
        logger.info("============================================================");
    }

    private void seedMember(String email, String firstName, String lastName, String enrollmentNo,
                            String accountStatus, int accType, String moderatorRoleStatus) {
        Integer existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM members WHERE u_Id = ?", Integer.class, email);
        if (existing != null && existing > 0) {
            return;
        }
        jdbc.update(
                "INSERT INTO members "
                        + "(u_Id, pwd, f_name, l_name, dob, email_Id, enr_No, gender, b_Id, p_Id, acc_type, account_status) "
                        + "VALUES (?, 'pass123', ?, ?, ?, ?, ?, 'm', 1, 1, ?, ?)",
                email, firstName, lastName,
                Timestamp.from(Instant.parse("1999-05-15T00:00:00Z")),
                email, enrollmentNo, accType, accountStatus);
        Integer memberId = jdbc.queryForObject(
                "SELECT m_Id FROM members WHERE u_Id = ?", Integer.class, email);
        if (memberId == null) {
            return;
        }
        jdbc.update("INSERT INTO edu_details (m_Id, d_Id) VALUES (?, 4)", memberId);
        jdbc.update("INSERT INTO edu_details (m_Id, d_Id) VALUES (?, 3)", memberId);
        jdbc.update("INSERT INTO proff_details (m_Id) VALUES (?)", memberId);
        if (moderatorRoleStatus != null) {
            jdbc.update(
                    "INSERT INTO moderator_role_assignments (member_id, status) VALUES (?, ?)",
                    memberId, moderatorRoleStatus);
        }
    }

    private void seedPendingApplication(String email, String firstName, String lastName, String enrollmentNo) {
        Integer existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM tempuserdata WHERE email_Id = ?", Integer.class, email);
        if (existing != null && existing > 0) {
            return;
        }
        jdbc.update(
                "INSERT INTO tempuserdata "
                        + "(enr_no, f_name, l_name, gender, dob, email_Id, p_id, b_id, email_verify, verify_flag, application_status) "
                        + "VALUES (?, ?, ?, 'f', ?, ?, 1, 1, 1, 1, 'PENDING_MODERATOR_REVIEW')",
                enrollmentNo, firstName, lastName,
                Timestamp.from(Instant.parse("2001-08-20T00:00:00Z")), email);
    }
}
