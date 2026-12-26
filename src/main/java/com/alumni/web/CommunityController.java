package com.alumni.web;

import com.alumni.admin.bo.UserAppBO;
import com.alumni.beans.DocRequestAppBean;
import com.alumni.beans.LoginBEAN;
import com.alumni.beans.RepotUserBEAN;
import com.alumni.bo.DocRequestAppBO;
import com.alumni.bo.SendRequestTobecomeModBO;
import com.alumni.bo.StudentBO;
import com.alumni.governance.GovernanceException;
import com.alumni.governance.MemberGovernanceService;
import com.alumni.service.EmailDeliveryService;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.server.ResponseStatusException;

import java.sql.SQLException;

@Controller
public class CommunityController {
    private static final Logger logger = LoggerFactory.getLogger(CommunityController.class);

    private final DocRequestAppBO docRequestBO;
    private final SendRequestTobecomeModBO moderatorRequestBO;
    private final StudentBO studentBO;
    private final UserAppBO userAppBO;
    private final EmailDeliveryService emailDeliveryService;
    private final MemberGovernanceService memberGovernanceService;

    public CommunityController(DocRequestAppBO docRequestBO,
                               SendRequestTobecomeModBO moderatorRequestBO,
                               StudentBO studentBO,
                               UserAppBO userAppBO,
                               EmailDeliveryService emailDeliveryService,
                               MemberGovernanceService memberGovernanceService) {
        this.docRequestBO = docRequestBO;
        this.moderatorRequestBO = moderatorRequestBO;
        this.studentBO = studentBO;
        this.userAppBO = userAppBO;
        this.emailDeliveryService = emailDeliveryService;
        this.memberGovernanceService = memberGovernanceService;
    }

    @GetMapping({"/document-request", "/DocApp.jsp"})
    public String documentRequest(@SessionAttribute(name = "loginBEAN", required = false) LoginBEAN user,
                                  @RequestParam(required = false) String status,
                                  org.springframework.ui.Model model,
                                  HttpServletResponse response) {
        if (user == null) {
            return "redirect:/login?validation=2";
        }
        setNoCache(response);
        model.addAttribute("notice", documentNotice(status));
        return "document-request";
    }

    @PostMapping({"/document-request", "/DocRequestAppSERVLET"})
    public String submitDocumentRequest(@SessionAttribute(name = "loginBEAN", required = false) LoginBEAN user,
                                        @RequestParam(required = false) String subject,
                                        @RequestParam(required = false) String description,
                                        HttpServletResponse response) {
        if (user == null) {
            return "redirect:/login?validation=2";
        }
        setNoCache(response);
        if (subject == null || subject.isBlank() || subject.length() > 50
                || description == null || description.isBlank() || description.length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Document request subject and description are required.");
        }

        DocRequestAppBean request = new DocRequestAppBean();
        request.setSubject(subject.trim());
        request.setData(description.trim());
        request.setPanding(1);
        try {
            if (docRequestBO.DocRequest(request, user.getM_id(), null) == 0) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "The document request could not be sent.");
            }
            String recipient = userAppBO.getemail(user.getM_id());
            if (recipient != null && !recipient.isBlank()) {
                try {
                    emailDeliveryService.sendDocumentRequestReceived(recipient);
                } catch (MailException exception) {
                    logger.error("Document-received email could not be sent for member {}", user.getM_id(), exception);
                    return "redirect:/document-request?status=sent-email-failed";
                }
            }
        } catch (SQLException exception) {
            logger.error("Document request could not be sent by member {}", user.getM_id(), exception);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The document request could not be sent.", exception);
        }
        return "redirect:/document-request?status=sent";
    }

    @PostMapping({"/moderator-request", "/SendRequestToBecomeMod"})
    public String submitModeratorRequest(@SessionAttribute(name = "loginBEAN", required = false) LoginBEAN user,
                                         HttpServletResponse response) {
        if (user == null) {
            return "redirect:/login?validation=2";
        }
        setNoCache(response);
        try {
            memberGovernanceService.submitModeratorAppointmentRequest(user.getM_id());
            return "redirect:/profileSERVLET?flag=2";
        } catch (GovernanceException exception) {
            if (exception.kind() == GovernanceException.Kind.CONFLICT) {
                return "redirect:/profileSERVLET?flag=1";
            }
            HttpStatus status = exception.kind() == GovernanceException.Kind.FORBIDDEN
                    ? HttpStatus.FORBIDDEN : HttpStatus.BAD_REQUEST;
            throw new ResponseStatusException(status, exception.getMessage(), exception);
        }
    }

    @PostMapping({"/members/report", "/ReportstudentSERVLET"})
    public String reportMember(@SessionAttribute(name = "loginBEAN", required = false) LoginBEAN user,
                               @RequestParam(name = "id", required = false) Integer memberId,
                               @RequestParam(name = "reportedId", required = false) Integer alternateMemberId,
                               @RequestParam(name = "message", required = false) String message,
                               @RequestParam(name = "msg", required = false) String legacyMessage,
                               HttpServletResponse response) {
        if (user == null) {
            return "redirect:/login?validation=2";
        }
        setNoCache(response);
        Integer reportedId = memberId != null ? memberId : alternateMemberId;
        String issue = message != null ? message : legacyMessage;
        if (reportedId == null || reportedId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Member ID is required.");
        }
        if (reportedId == user.getM_id()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A member cannot report their own profile.");
        }
        if (issue == null || issue.isBlank()) {
            issue = "No message";
        } else if (issue.length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Report message is too long.");
        }

        RepotUserBEAN report = new RepotUserBEAN();
        report.setReportedId(reportedId);
        report.setReporterId(user.getM_id());
        report.setIssuMsg(issue.trim());
        try {
            if (studentBO.checkReportedUser(report) >= 10) {
                return "redirect:/StudentSERVLET?id=" + reportedId + "&flag=4";
            }
            if (studentBO.checkReporterUser(report) > 0) {
                return "redirect:/StudentSERVLET?id=" + reportedId + "&flag=1";
            }
            studentBO.reportStudent(report);
        } catch (SQLException exception) {
            logger.error("Member {} could not be reported by member {}", reportedId, user.getM_id(), exception);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The report could not be submitted.", exception);
        }
        return "redirect:/StudentSERVLET?id=" + reportedId + "&flag=2";
    }

    private String documentNotice(String status) {
        if ("sent".equals(status)) {
            return "Document request sent.";
        }
        if ("sent-email-failed".equals(status)) {
            return "Document request sent, but the confirmation email could not be delivered.";
        }
        return null;
    }

    private void setNoCache(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-cache,no-store,must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setHeader("Expires", "0");
    }
}
