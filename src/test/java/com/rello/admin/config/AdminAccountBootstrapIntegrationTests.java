package com.rello.admin.config;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.rello.admin.bo.AdminLoginBO;
import com.rello.admin.repository.AdminAccountRepository;

@SpringBootTest(properties = {
		"rello.admin.bootstrap.username=bootstrap-test-admin",
		"rello.admin.bootstrap.password=test-only-bootstrap-passphrase"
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
