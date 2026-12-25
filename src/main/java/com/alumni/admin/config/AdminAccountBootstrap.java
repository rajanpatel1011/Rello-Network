package com.alumni.admin.config;

import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import com.alumni.admin.entity.AdminAccount;
import com.alumni.admin.repository.AdminAccountRepository;
import org.springframework.security.crypto.password.PasswordEncoder;

@Component
public class AdminAccountBootstrap implements ApplicationRunner {
	private static final int MIN_PASSWORD_BYTES = 12;
	private static final int MAX_PASSWORD_BYTES = 72;

	private final AdminAccountRepository adminAccountRepository;
	private final PasswordEncoder passwordEncoder;
	private final String username;
	private final String password;

	public AdminAccountBootstrap(AdminAccountRepository adminAccountRepository, PasswordEncoder passwordEncoder,
			@Value("${alumni.admin.bootstrap.username:}") String username,
			@Value("${alumni.admin.bootstrap.password:}") String password) {
		this.adminAccountRepository = adminAccountRepository;
		this.passwordEncoder = passwordEncoder;
		this.username = username;
		this.password = password;
	}

	@Override
	public void run(ApplicationArguments args) {
		boolean hasUsername = !username.isBlank();
		boolean hasPassword = !password.isBlank();
		if (!hasUsername && !hasPassword) {
			return;
		}
		if (!hasUsername || !hasPassword) {
			throw new IllegalStateException("Both administrator bootstrap username and password must be configured.");
		}
		if (adminAccountRepository.count() > 0) {
			return;
		}

		String normalizedUsername = username.trim();
		int passwordBytes = password.getBytes(StandardCharsets.UTF_8).length;
		if (normalizedUsername.length() > 100 || passwordBytes < MIN_PASSWORD_BYTES
				|| passwordBytes > MAX_PASSWORD_BYTES) {
			throw new IllegalStateException("Administrator bootstrap credentials do not meet the required limits.");
		}

		adminAccountRepository.save(new AdminAccount(normalizedUsername, passwordEncoder.encode(password)));
	}
}
