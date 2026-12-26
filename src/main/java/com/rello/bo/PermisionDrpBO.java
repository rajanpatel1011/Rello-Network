package com.rello.bo;

import java.sql.SQLException;
import java.util.List;

import com.rello.beans.PermisionDrpBEAN;
import com.rello.dao.PermisionDrpDAO;
import org.springframework.stereotype.Service;

@Service
public class PermisionDrpBO {

	public List<PermisionDrpBEAN> perm() throws ClassNotFoundException, SQLException {

		PermisionDrpDAO pDrpDAO = new PermisionDrpDAO();
		List<PermisionDrpBEAN> pdb = pDrpDAO.perm();
		return pdb;
	}

}
