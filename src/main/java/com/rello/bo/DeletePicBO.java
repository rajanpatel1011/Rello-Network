package com.rello.bo;

import java.sql.SQLException;

import com.rello.dao.DeletePicDAO;
import com.rello.beans.PhotoUploadBean;
import org.springframework.stereotype.Service;

@Service
public class DeletePicBO {
	public String ownedPhotoPath(int photoId, int memberId) throws SQLException {
		return new DeletePicDAO().ownedPhotoPath(photoId, memberId);
	}

	public int deleteOwnedPhoto(int photoId, int memberId) throws SQLException {
		return new DeletePicDAO().deleteOwnedPhoto(photoId, memberId);
	}

	public void deletePhoto(PhotoUploadBean bean) throws SQLException {
		DeletePicDAO dao = new DeletePicDAO();
		dao.delectPhoto(bean);

	}

	public String SelectPhoto(PhotoUploadBean bean) throws SQLException {
		DeletePicDAO dao = new DeletePicDAO();
		String s = dao.selectPhoto(bean);
		return s;

	}

}
