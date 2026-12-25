package com.alumni.admin.config;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.alumni.admin.bo.AdminLoginBO;
import com.alumni.admin.repository.AdminAccountRepository;

@SpringBootTest(properties = {
		"alumni.admin.bootstrap.username=bootstrap-test-admin",
		"alumni.admin.bootstrap.password=test-only-bootstrap-passphrase"
})
class AdminAccountBootstrapIntegrationTests {
	@Autowired
	private AdminAccountRepository adminAccountRepository;

	@Autowired
	private AdminLoginBO adminLoginBO;

	@Test
	void bootstrappedAdminCanLogInWithTheConfiguredPassword() throws Exception {
		var account = adminAccountRepository.findByUsernameIgnoreCase("bootstrap-test-admin").orElseThrow();

		assertNotEquals("test-only-bootstrap-passphrase", account.getPasswordHash());
		assertTrue(adminLoginBO.login("bootstrap-test-admin", "test-only-bootstrap-passphrase").isLoggedin());
	}
}
