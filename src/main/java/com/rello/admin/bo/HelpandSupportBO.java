package com.rello.admin.bo;

import java.sql.SQLException;
import java.util.List;

import com.rello.admin.beans.HelpandSupportBEAN;
import com.rello.admin.dao.HelpandSupportDAO;
import com.rello.service.EmailDeliveryService;
import org.springframework.stereotype.Service;

@Service
public class HelpandSupportBO {
	private final HelpandSupportDAO helpAndSupportDAO;
	private final EmailDeliveryService emailDeliveryService;

	public HelpandSupportBO(HelpandSupportDAO helpAndSupportDAO, EmailDeliveryService emailDeliveryService) {
		this.helpAndSupportDAO = helpAndSupportDAO;
		this.emailDeliveryService = emailDeliveryService;
	}

	public List<HelpandSupportBEAN> HelpandSupportDisplay() throws SQLException {
		return helpAndSupportDAO.HelpandSupportDisplay();
	}

	public void deleteHelpandSupport(int requestId) throws SQLException {
		helpAndSupportDAO.deleteHelpandSupport(requestId);
	}

	public boolean replyToRequest(int requestId, String reply) throws SQLException {
		HelpandSupportBEAN request = helpAndSupportDAO.findHelpandSupport(requestId);
		if (request == null) {
			return false;
		}
		emailDeliveryService.sendSupportReply(request.getEmail_id(), reply);
		helpAndSupportDAO.deleteHelpandSupport(requestId);
		return true;
	}
}
