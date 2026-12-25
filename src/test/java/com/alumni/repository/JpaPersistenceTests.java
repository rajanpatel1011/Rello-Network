package com.alumni.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.alumni.bo.ForumBO;
import com.alumni.bo.ProfileBO;
import com.alumni.dao.ConnectionDAO;
import com.alumni.dao.GalleryAlbumUploadDAO;
import com.alumni.dao.PhotoUploadDAO;
import com.alumni.entity.EmailVerify;
import com.alumni.entity.Event;
import com.alumni.entity.TempUserData;

@SpringBootTest
@Transactional
class JpaPersistenceTests {

	@Autowired
	private EmailVerifyRepository emailVerifyRepository;

	@Autowired
	private TempUserDataRepository tempUserDataRepository;

	@Autowired
	private EventRepository eventRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void connectionDaoUsesEmbeddedDataSourceWithoutDedicatedDatabase() throws Exception {
		try (Connection connection = ConnectionDAO.getConnection()) {
			assertNotNull(connection);
			assertFalse(connection.isClosed());
		}
	}

	@Test
	void connectionDaoPropagatesAndTracesSqlFailures() throws Exception {
		try (Connection connection = ConnectionDAO.getConnection()) {
			assertThrows(SQLException.class, () -> {
				try (var statement = connection.prepareStatement("SELECT * FROM missing_trace_test_table")) {
					statement.executeQuery();
				}
			});
		}
	}

	@Test
	void emailVerifyAndTempUserDataRepositoriesPersistAgainstEmbeddedJpa() {
		EmailVerify savedVerify = emailVerifyRepository.save(new EmailVerify("tok123", "654321"));
		assertNotNull(savedVerify.getId());
		assertTrue(emailVerifyRepository.findByTokenAndCode("tok123", "654321").isPresent());

		TempUserData tempUser = new TempUserData();
		tempUser.setEnrollmentNo("ENR001");
		tempUser.setFirstName("Asha");
		tempUser.setLastName("Patel");
		tempUser.setGender("F");
		tempUser.setEmailId("asha@example.com");
		tempUser.setPassoutYearId(1);
		tempUser.setBranchId(1);
		tempUser.setVeryCodeId(savedVerify.getId());
		tempUser.setVerifyFlag(1);

		TempUserData savedUser = tempUserDataRepository.save(tempUser);
		assertNotNull(savedUser.getId());
		assertEquals(savedVerify.getId(),
				tempUserDataRepository.findByEmailId("asha@example.com").orElseThrow().getVeryCodeId());
	}

	@Test
	void eventRepositoryFiltersByVisibilityFlag() {
		Event visible = new Event();
		visible.setTitle("Annual Meetup");
		visible.setDescription("Spring Boot Alumni Meetup");
		visible.setDateTime(LocalDateTime.now());
		visible.setFlag(1);
		eventRepository.save(visible);

		Event hidden = new Event();
		hidden.setTitle("Draft Event");
		hidden.setDescription("Hidden");
		hidden.setDateTime(LocalDateTime.now().minusDays(1));
		hidden.setFlag(0);
		eventRepository.save(hidden);

		List<Event> activeEvents = eventRepository.findByFlagOrderByDateTimeDescIdDesc(1);
		assertTrue(activeEvents.stream().anyMatch(e -> "Annual Meetup".equals(e.getTitle())));
		assertTrue(activeEvents.stream().noneMatch(e -> "Draft Event".equals(e.getTitle())));
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	void memberGalleryForumAndProfileDaosRunAgainstEmbeddedSchema() throws Exception {
		String userId = "schema-" + UUID.randomUUID().toString().substring(0, 12);
		jdbcTemplate.update(
				"INSERT INTO members(u_Id,pwd,f_name,l_name,email_Id,gender,b_Id,p_Id,highest_degree) "
						+ "VALUES(?,?,?,?,?,?,?,?,?)",
				userId, "test-password", "Schema", "Test", userId + "@example.com", "F", 1, 1, "B.E");
		int memberId = jdbcTemplate.queryForObject(
				"SELECT m_Id FROM members WHERE u_Id=?", Integer.class, userId);

		try {
			jdbcTemplate.update(
					"INSERT INTO edu_details(m_Id,d_Id,college_name) VALUES(?,?,?)",
					memberId, 1, "Test University");
			jdbcTemplate.update(
					"INSERT INTO member_hob(m_Id,hob_id) VALUES(?,?)", memberId, 1);
			jdbcTemplate.update(
					"INSERT INTO proff_details(m_Id) VALUES(?)", memberId);

			jdbcTemplate.update(
					"INSERT INTO album(uplodr_Id,perm_Id,date_time,caption,upload_pic,albm_name,"
							+ "creator_Id,albm_pic,details,creation_dttime,taken_dttime,delete_flag) "
							+ "VALUES(?,1,CURRENT_TIMESTAMP,'caption','photo.jpg','Schema Test Album',"
							+ "?, 'photo.jpg','details',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,'0')",
					memberId, memberId);
			int albumId = jdbcTemplate.queryForObject(
					"SELECT a_Id FROM album WHERE albm_name='Schema Test Album' AND uplodr_Id=?",
					Integer.class, memberId);
			jdbcTemplate.update(
					"INSERT INTO photos(a_Id,ph_title,picture_loc,creator_Id,catption,perm_Id,"
							+ "creation_dttime,taken_dttime) VALUES(?,'Schema Test Photo','photo.jpg',?,"
							+ "'caption',1,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)",
					albumId, memberId);

			jdbcTemplate.update(
					"INSERT INTO forum(p_sub,perm_Id,creator_Id,date_time,No_Of_cmt,desription) "
							+ "VALUES('Schema Test Forum',1,?,CURRENT_TIMESTAMP,1,'Forum schema test')",
					memberId);
			int forumId = jdbcTemplate.queryForObject(
					"SELECT f_Id FROM forum WHERE p_sub='Schema Test Forum' AND creator_Id=?",
					Integer.class, memberId);
			jdbcTemplate.update(
					"INSERT INTO comment(f_Id,cmt_data,m_Id,date_time,rate) "
							+ "VALUES(?,'Schema test comment',?,CURRENT_TIMESTAMP,'0')",
					forumId, memberId);
			int commentId = jdbcTemplate.queryForObject(
					"SELECT c_Id FROM comment WHERE f_Id=? AND m_Id=?", Integer.class, forumId, memberId);
			jdbcTemplate.update(
					"INSERT INTO pinned_forum(Pinned_Id,m_Id,f_Id) VALUES(?,?,?)",
					memberId + 1000000, memberId, forumId);
			jdbcTemplate.update(
					"INSERT INTO ratecmt(cmt_Id,m_Id) VALUES(?,?)", commentId, memberId);

			assertFalse(new GalleryAlbumUploadDAO().view(1, 1).isEmpty());
			assertFalse(new PhotoUploadDAO().view(1, 1, albumId).isEmpty());
			assertTrue(new ForumBO().forum(1, 1, memberId).stream()
					.anyMatch(forum -> "Schema Test Forum".equals(forum.getP_sub())));

			ProfileBO profileBO = new ProfileBO();
			var profile = profileBO.fetch(memberId);
			assertNotNull(profile);
			assertNotNull(profile.getEducation());
			assertFalse(profile.getMemhobbieshobbies().isEmpty());
			assertEquals(1, profile.getJob().size());
			assertEquals(2, profileBO.getAllDegrees().size());
			assertEquals(3, profileBO.getAllListOfHobbies().size());
		} finally {
			jdbcTemplate.update("DELETE FROM ratecmt WHERE m_Id=?", memberId);
			jdbcTemplate.update("DELETE FROM pinned_forum WHERE m_Id=?", memberId);
			jdbcTemplate.update("DELETE FROM comment WHERE m_Id=?", memberId);
			jdbcTemplate.update("DELETE FROM forum WHERE creator_Id=?", memberId);
			jdbcTemplate.update("DELETE FROM photos WHERE creator_Id=?", memberId);
			jdbcTemplate.update("DELETE FROM album WHERE uplodr_Id=?", memberId);
			jdbcTemplate.update("DELETE FROM edu_details WHERE m_Id=?", memberId);
			jdbcTemplate.update("DELETE FROM member_hob WHERE m_Id=?", memberId);
			jdbcTemplate.update("DELETE FROM proff_details WHERE m_Id=?", memberId);
			jdbcTemplate.update("DELETE FROM members WHERE m_Id=?", memberId);
		}
	}
}
