package com.rello.bo;

import java.sql.SQLException;

import com.rello.beans.LoginBEAN;
import com.rello.dao.LoginDAO;

public class LoginBO {

	public LoginBEAN login(String userId, String password) throws SQLException {
		LoginDAO loginDAO = new LoginDAO();
		LoginBEAN loginBEAN = loginDAO.login(userId, password);
		return loginBEAN;
	}

}
