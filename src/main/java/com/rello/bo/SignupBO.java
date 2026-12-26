package com.rello.bo;

import java.sql.SQLException;

import com.rello.beans.SignupBEAN;
import com.rello.dao.SignupDAO;

public class SignupBO {
	public SignupBEAN signup(SignupBEAN signupBEAN) throws ClassNotFoundException, SQLException {
		SignupDAO signupDAO = new SignupDAO();
		SignupBEAN signupBEAN1 = signupDAO.signup(signupBEAN);
		return signupBEAN1;
	}
}
