package com.rello.bo;

import com.rello.beans.DocRequestAppBean;
import com.rello.dao.DocRequestAppDAO;
import org.springframework.stereotype.Service;
import java.sql.SQLException;

@Service
public class DocRequestAppBO {

	public int DocRequest(DocRequestAppBean app, int m_id, String email) throws SQLException {
		return new DocRequestAppDAO().sendDocRequest(app, m_id, email);

	}

}
