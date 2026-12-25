package com.alumni.admin.bo;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.alumni.admin.entity.AdminAccount;
import com.alumni.admin.repository.AdminAccountRepository;

class AdminLoginBOTests {
	@Test
	void authenticatesOnlyWhenThePasswordMatchesItsStoredHash() throws Exception {
		AdminAccountRepository repository = mock(AdminAccountRepository.class);
		BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
		String password = "a-long-bootstrap-password";
		AdminAccount account = new AdminAccount("site-admin", passwordEncoder.encode(password));
		when(repository.findByUsernameIgnoreCase("site-admin")).thenReturn(Optional.of(account));
		AdminLoginBO login = new AdminLoginBO(repository, passwordEncoder);

		assertTrue(login.login("site-admin", password).isLoggedin());
		assertFalse(login.login("site-admin", "incorrect-password").isLoggedin());
		assertFalse(login.login("unknown-admin", password).isLoggedin());
	}
}
