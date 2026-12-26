package com.rello.bo;

import java.sql.SQLException;

import com.rello.beans.RepotUserBEAN;
import com.rello.dao.StudentDAO;
import org.springframework.stereotype.Service;

@Service
public class StudentBO {

	public void reportStudent(RepotUserBEAN bean) throws SQLException {
		StudentDAO dao = new StudentDAO();
		dao.reportStudent(bean);
	}

	public int checkReporterUser(RepotUserBEAN bean) throws SQLException {
		StudentDAO dao = new StudentDAO();
		return dao.checkReporterUser(bean);
	}

	public int checkReportedUser(RepotUserBEAN bean) throws SQLException {
		StudentDAO dao = new StudentDAO();
		return dao.checkReportedUser(bean);
	}
}
