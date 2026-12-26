package com.alumni.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.alumni.admin.beans.InitModBEAN;
import com.alumni.admin.dao.InitModDAO;
import com.alumni.beans.ModeratorRequestBean;
import com.alumni.dao.ModeratorRequestDAO;

/** Both legacy promotion paths must keep the role assignment in step with acc_type. */
@SpringBootTest
class ModeratorPromotionAssignmentTests {

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void createLegacyTables() {
        // Not part of the embedded schema; shaped like the legacy MySQL tables.
        jdbc.execute("CREATE TABLE init_mod (in_mod_Id INTEGER AUTO_INCREMENT PRIMARY KEY, m_Id INTEGER)");
        jdbc.execute("CREATE TABLE moderator (mod_Id INTEGER AUTO_INCREMENT PRIMARY KEY, m_Id INTEGER, "
                + "mod_Id1 INTEGER, mod_Id2 INTEGER)");
        jdbc.update("INSERT INTO members (m_Id, acc_type) VALUES (9101, 0)");
    }

    @AfterEach
    void cleanUp() {
        jdbc.execute("DROP TABLE init_mod");
        jdbc.execute("DROP TABLE moderator");
        jdbc.update("DELETE FROM moderator_role_assignments WHERE member_id = 9101");
        jdbc.update("DELETE FROM members WHERE m_Id = 9101");
    }

    @Test
    void initialModeratorPromotionRecordsOneAssignment() throws Exception {
        InitModBEAN bean = new InitModBEAN();
        bean.setM_Id(9101);

        new InitModDAO().BecomeInitMod(bean);
        new InitModDAO().BecomeInitMod(bean);

        assertEquals(List.of("ACTIVE"), assignments());
    }

    @Test
    void moderatorVotePromotionRecordsAssignment() {
        ModeratorRequestBean bean = new ModeratorRequestBean();
        bean.setM_id(9101);

        new ModeratorRequestDAO().UserGrantedAsMod(bean);

        assertEquals(List.of("ACTIVE"), assignments());
    }

    private List<String> assignments() {
        return jdbc.queryForList(
                "SELECT status FROM moderator_role_assignments WHERE member_id = 9101", String.class);
    }
}
