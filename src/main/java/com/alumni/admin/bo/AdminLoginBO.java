package com.alumni.admin.bo;

import com.alumni.admin.beans.AdminLoginBEAN;
import com.alumni.admin.repository.AdminAccountRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.sql.SQLException;

@Service
public class AdminLoginBO {
	private final AdminAccountRepository adminAccountRepository;
	private final PasswordEncoder passwordEncoder;

	public AdminLoginBO(AdminAccountRepository adminAccountRepository, PasswordEncoder passwordEncoder) {
		this.adminAccountRepository = adminAccountRepository;
		this.passwordEncoder = passwordEncoder;
	}

	public AdminLoginBEAN login(String username, String password) throws SQLException {
		AdminLoginBEAN result = new AdminLoginBEAN();
		try {
			adminAccountRepository.findByUsernameIgnoreCase(username.trim())
					.filter(account -> passwordEncoder.matches(password, account.getPasswordHash()))
					.ifPresent(account -> {
						result.setId(account.getId());
						result.setUserName(account.getUsername());
						result.setLoggedin(true);
					});
			return result;
		} catch (DataAccessException exception) {
			throw new SQLException("Administrator login is temporarily unavailable.", exception);
		}
	}
}
