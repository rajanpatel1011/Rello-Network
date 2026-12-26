package com.rello.bo;

import java.sql.SQLException;
import java.util.List;

import com.rello.beans.DeleteAlbumBEAN;
import com.rello.dao.DeleteAlbumDAO;
import org.springframework.stereotype.Service;

@Service
public class DeleteAlbumBO {
	public List<String> ownedAlbumMediaPaths(int albumId, int memberId) throws SQLException {
		return new DeleteAlbumDAO().ownedAlbumMediaPaths(albumId, memberId);
	}

	public int deleteOwnedAlbum(int albumId, int memberId) throws SQLException {
		return new DeleteAlbumDAO().deleteOwnedAlbum(albumId, memberId);
	}
	public List<DeleteAlbumBEAN> DeleteAlbum(DeleteAlbumBEAN bean) throws ClassNotFoundException, SQLException {

		DeleteAlbumDAO DAO = new DeleteAlbumDAO();
		List<DeleteAlbumBEAN> DeleteAlbumBEAN = DAO.deleteAlbum(bean);
		return DeleteAlbumBEAN;
	}

	public void deletepic(DeleteAlbumBEAN bean) {
		DeleteAlbumDAO dao = new DeleteAlbumDAO();
		dao.deletePhotoPath(bean);

	}

	public String selectImagepath(DeleteAlbumBEAN bean) {
		DeleteAlbumDAO DAO = new DeleteAlbumDAO();
		String albumPath = DAO.selectAlbumpic(bean);
		return albumPath;
	}

	public void deletealbum(DeleteAlbumBEAN bean) {
		DeleteAlbumDAO DAO = new DeleteAlbumDAO();
		DAO.deleteAlbumPic(bean);

	}

}
