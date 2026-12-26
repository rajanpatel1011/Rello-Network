package com.rello.admin.bo;

import java.sql.SQLException;
import java.util.List;

import com.rello.admin.beans.InitModBEAN;
import com.rello.admin.dao.InitModDAO;
import org.springframework.stereotype.Service;

@Service
public class InitModBO {

	public List<InitModBEAN> getIntUserList() throws SQLException {
		InitModDAO dao = new InitModDAO();
		return dao.getIntUserList();
	}

	public int getMemId(int d) throws SQLException {
		InitModDAO dao = new InitModDAO();
		return dao.getMemId(d);
	}

	public void BecomeInitMod(InitModBEAN bean) throws SQLException {
		InitModDAO dao = new InitModDAO();
		dao.BecomeInitMod(bean);
	}
}
