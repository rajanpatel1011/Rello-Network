package com.rello.bo;

import java.sql.SQLException;

import com.rello.beans.EmailVerificationCodeBEAN;
import com.rello.dao.EmailVerificationCodeDAO;

public class EmailVerificationCodeBO {

	public EmailVerificationCodeBEAN checkCode(EmailVerificationCodeBEAN emailVerificationCodeBEAN)
			throws SQLException {
		EmailVerificationCodeDAO emailVerificationCodeDAO = new EmailVerificationCodeDAO();
		EmailVerificationCodeBEAN emailVerificationCodeBEAN1 = emailVerificationCodeDAO
				.checkCode(emailVerificationCodeBEAN);
		return emailVerificationCodeBEAN1;
	}

}
