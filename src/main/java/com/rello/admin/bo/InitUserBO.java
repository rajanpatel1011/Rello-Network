package com.rello.admin.bo;

import java.sql.SQLException;

import com.rello.admin.beans.InitBEAN;
import com.rello.admin.dao.InitUserDAO;
import org.springframework.stereotype.Service;

@Service
public class InitUserBO {

	public InitBEAN adduser(InitBEAN bean) throws SQLException {
		InitUserDAO dao = new InitUserDAO();
		InitBEAN bean1 = dao.adduser(bean);
		return bean1;
	}

}
