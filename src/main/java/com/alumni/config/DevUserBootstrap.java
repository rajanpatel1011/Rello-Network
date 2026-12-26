package com.alumni.config;

import java.sql.Timestamp;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Optional file-based bootstrap runner for dev/test regular Member and Moderator
 * accounts, mirroring {@code AdminAccountBootstrap}. Configured via
 * {@code config/dev-users-bootstrap.properties} (gitignored) or environment variables.
 */
@Component
public class DevUserBootstrap implements ApplicationRunner {
    private static final Logger logger = LoggerFactory.getLogger(DevUserBootstrap.class);

    private final JdbcTemplate jdbc;
    private final String memberUsername;
    private final String memberPassword;
    private final String moderatorUsername;
    private final String moderatorPassword;

    public DevUserBootstrap(
            JdbcTemplate jdbc,
            @Value("${alumni.dev.member.username:}") String memberUsername,
            @Value("${alumni.dev.member.password:}") String memberPassword,
            @Value("${alumni.dev.moderator.username:}") String moderatorUsername,
            @Value("${alumni.dev.moderator.password:}") String moderatorPassword) {
        this.jdbc = jdbc;
        this.memberUsername = memberUsername;
        this.memberPassword = memberPassword;
        this.moderatorUsername = moderatorUsername;
        this.moderatorPassword = moderatorPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        seedIfConfigured(memberUsername, memberPassword, "Dev", "Member", "DEV-MEM-001", false);
        seedIfConfigured(moderatorUsername, moderatorPassword, "Dev", "Moderator", "DEV-MOD-001", true);
    }

    private void seedIfConfigured(String username, String password, String firstName, String lastName,
                                  String enrollmentNo, boolean moderator) {
        boolean hasUser = username != null && !username.isBlank();
        boolean hasPass = password != null && !password.isBlank();
        if (!hasUser && !hasPass) {
            return;
        }
        if (!hasUser || !hasPass) {
            throw new IllegalStateException(
                    "Both username and password must be configured for dev "
                            + (moderator ? "moderator" : "member") + " bootstrap account.");
        }

        String normalized = username.trim();
        Integer existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM members WHERE u_Id = ?", Integer.class, normalized);
        if (existing != null && existing > 0) {
            return;
        }

        jdbc.update(
                "INSERT INTO members "
                        + "(u_Id, pwd, f_name, l_name, dob, email_Id, enr_No, gender, b_Id, p_Id, acc_type, account_status) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, 'm', 1, 1, ?, 'ACTIVE')",
                normalized, password, firstName, lastName,
                Timestamp.from(Instant.parse("2000-01-01T00:00:00Z")),
                normalized, enrollmentNo, moderator ? 1 : 0);

        Integer memberId = jdbc.queryForObject(
                "SELECT m_Id FROM members WHERE u_Id = ?", Integer.class, normalized);
        if (memberId == null) {
            return;
        }
        jdbc.update("INSERT INTO edu_details (m_Id, d_Id) VALUES (?, 4)", memberId);
        jdbc.update("INSERT INTO edu_details (m_Id, d_Id) VALUES (?, 3)", memberId);
        jdbc.update("INSERT INTO proff_details (m_Id) VALUES (?)", memberId);
        if (moderator) {
            jdbc.update(
                    "INSERT INTO moderator_role_assignments (member_id, status) VALUES (?, 'ACTIVE')",
                    memberId);
        }
        logger.info("Bootstrapped dev {} account: {}", moderator ? "moderator" : "member", normalized);
    }
}
