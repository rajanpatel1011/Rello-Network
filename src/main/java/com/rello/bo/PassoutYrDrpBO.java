package com.rello.bo;

import java.sql.SQLException;
import java.util.List;

import com.rello.beans.PassoutYrDrpBEAN;
import com.rello.dao.PassoutYrDrpDAO;

public class PassoutYrDrpBO {
	public List<PassoutYrDrpBEAN> p_years() throws ClassNotFoundException, SQLException {
		PassoutYrDrpDAO passoutYrDepDAO = new PassoutYrDrpDAO();
		List<PassoutYrDrpBEAN> passoutYrDrpBEAN = passoutYrDepDAO.p_years();
		return passoutYrDrpBEAN;
	}
}
