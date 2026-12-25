package com.alumni.admin.config;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.alumni.admin.entity.AdminAccount;
import com.alumni.admin.repository.AdminAccountRepository;

class AdminAccountBootstrapTests {
	@Test
	void createsHashedAdminWhenNoAccountExists() throws Exception {
		AdminAccountRepository repository = org.mockito.Mockito.mock(AdminAccountRepository.class);
		PasswordEncoder passwordEncoder = org.mockito.Mockito.mock(PasswordEncoder.class);
		when(repository.count()).thenReturn(0L);
		when(passwordEncoder.encode("a-long-bootstrap-password")).thenReturn("bcrypt-hash");

		AdminAccountBootstrap bootstrap = new AdminAccountBootstrap(repository, passwordEncoder, "site-admin",
				"a-long-bootstrap-password");
		bootstrap.run(new DefaultApplicationArguments());

		verify(repository).save(org.mockito.ArgumentMatchers.argThat(account ->
				account.getUsername().equals("site-admin") && account.getPasswordHash().equals("bcrypt-hash")));
	}

	@Test
	void skipsBootstrapWhenAnAdminAlreadyExists() throws Exception {
		AdminAccountRepository repository = org.mockito.Mockito.mock(AdminAccountRepository.class);
		PasswordEncoder passwordEncoder = org.mockito.Mockito.mock(PasswordEncoder.class);
		when(repository.count()).thenReturn(1L);

		AdminAccountBootstrap bootstrap = new AdminAccountBootstrap(repository, passwordEncoder, "site-admin",
				"a-long-bootstrap-password");
		bootstrap.run(new DefaultApplicationArguments());

		verify(repository, never()).save(any(AdminAccount.class));
		verify(passwordEncoder, never()).encode(any());
	}

	@Test
	void rejectsIncompleteBootstrapCredentials() {
		AdminAccountRepository repository = org.mockito.Mockito.mock(AdminAccountRepository.class);
		PasswordEncoder passwordEncoder = org.mockito.Mockito.mock(PasswordEncoder.class);
		AdminAccountBootstrap bootstrap = new AdminAccountBootstrap(repository, passwordEncoder, "site-admin", "");

		assertThrows(IllegalStateException.class, () -> bootstrap.run(new DefaultApplicationArguments()));
	}
}
