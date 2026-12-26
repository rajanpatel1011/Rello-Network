package com.rello.bo;

import java.sql.SQLException;

import org.springframework.stereotype.Service;

import com.rello.beans.EmailVerificationBEAN;
import com.rello.dao.EmailVerificationDAO;

@Service
public class EmailVerificationBO {
	private final EmailVerificationDAO emailVerificationDAO;

	public EmailVerificationBO(EmailVerificationDAO emailVerificationDAO) {
		this.emailVerificationDAO = emailVerificationDAO;
	}

	public EmailVerificationBEAN sendCode(EmailVerificationBEAN emailVerificationBEAN)
			throws ClassNotFoundException, SQLException {
		return emailVerificationDAO.sendCode(emailVerificationBEAN);
	}

}
