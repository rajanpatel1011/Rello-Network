package com.rello.bo;

import java.sql.SQLException;
import java.util.List;

import com.rello.beans.BranchDrpBEAN;
import com.rello.dao.BranchDrpDAO;

public class BranchDrpBO {
	public List<BranchDrpBEAN> branch() throws ClassNotFoundException, SQLException {
		BranchDrpDAO branchDrpDAO = new BranchDrpDAO();
		List<BranchDrpBEAN> branchDrpBEAN = branchDrpDAO.branch();
		return branchDrpBEAN;
	}
}
