package com.alumni.web;

import com.alumni.admin.beans.UserAppBEAN;
import com.alumni.admin.bo.UserAppBO;
import com.alumni.beans.LoginBEAN;
import com.alumni.beans.ModeratorRequestBean;
import com.alumni.beans.ReportedUserBEAN;
import com.alumni.bo.ModerratorRequestBO;
import com.alumni.bo.ReportedUserBO;
import com.alumni.bo.UserRequestBO;
import com.alumni.governance.AccountStatus;
import com.alumni.governance.GovernanceException;
import com.alumni.governance.MemberGovernanceService;
import com.alumni.governance.MemberVerificationService;
import com.alumni.governance.PendingApplication;
import com.alumni.governance.ReviewDecision;
import com.alumni.governance.VerificationOutcome;
import com.alumni.service.EmailDeliveryService;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.server.ResponseStatusException;

import java.sql.SQLException;
import java.util.List;

@Controller
public class ModerationController {
    private static final Logger logger = LoggerFactory.getLogger(ModerationController.class);

    private final UserAppBO documentRequestBO;
    private final UserRequestBO userRequestBO;
    private final ModerratorRequestBO moderatorRequestBO;
    private final ReportedUserBO reportedUserBO;
    private final EmailDeliveryService emailDeliveryService;
    private final MemberVerificationService memberVerificationService;
    private final MemberGovernanceService memberGovernanceService;

    public ModerationController(UserAppBO documentRequestBO,
                                UserRequestBO userRequestBO,
                                ModerratorRequestBO moderatorRequestBO,
                                ReportedUserBO reportedUserBO,
                                EmailDeliveryService emailDeliveryService,
                                MemberVerificationService memberVerificationService,
                                MemberGovernanceService memberGovernanceService) {
        this.documentRequestBO = documentRequestBO;
        this.userRequestBO = userRequestBO;
        this.moderatorRequestBO = moderatorRequestBO;
        this.reportedUserBO = reportedUserBO;
        this.emailDeliveryService = emailDeliveryService;
        this.memberVerificationService = memberVerificationService;
        this.memberGovernanceService = memberGovernanceService;
    }

    @GetMapping({"/moderation/document-requests", "/admin/userApp.jsp"})
    public String documentRequests(@SessionAttribute(name = "loginBEAN", required = false) LoginBEAN user,
                                   Model model,
                                   HttpServletResponse response) {
        requireModerator(user);
        setNoCache(response);
        try {
            List<UserAppBEAN> requests = documentRequestBO.displayApp();
            model.addAttribute("documentRequests", requests == null ? List.of() : requests);
            return "document-requests";
        } catch (SQLException exception) {
            logger.error("Document request queue could not be loaded", exception);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Document request queue is temporarily unavailable.", exception);
        }
    }

    @PostMapping("/moderation/document-requests/{requestId}/delete")
    public String deleteDocumentRequest(@SessionAttribute(name = "loginBEAN", required = false) LoginBEAN user,
                                        @RequestParam(name = "requestId", required = false) Integer requestId,
                                        @RequestParam(name = "result", required = false) Integer legacyRequestId,
                                        @PathVariable(name = "requestId", required = false) Integer pathRequestId,
                                        HttpServletResponse response) {
        requireModerator(user);
        setNoCache(response);
        Integer id = pathRequestId != null ? pathRequestId
                : (requestId != null ? requestId : legacyRequestId);
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Document request ID is required.");
        }
        try {
            documentRequestBO.deleteApp(id);
        } catch (SQLException exception) {
            logger.error("Document request {} could not be deleted", id, exception);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Document request could not be deleted.", exception);
        }
        return "redirect:/moderation/document-requests";
    }

    @PostMapping("/moderation/document-requests/{requestId}/status")
    public String updateDocumentRequestStatus(
            @SessionAttribute(name = "loginBEAN", required = false) LoginBEAN user,
            @RequestParam(name = "requestId", required = false) Integer requestId,
            @RequestParam(name = "result", required = false) Integer legacyRequestId,
            @RequestParam(required = false) String status,
            @PathVariable(name = "requestId", required = false) Integer pathRequestId,
            HttpServletResponse response) {
        requireModerator(user);
        setNoCache(response);
        Integer id = pathRequestId != null ? pathRequestId
                : (requestId != null ? requestId : legacyRequestId);
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Document request ID is required.");
        }
        try {
            int current = documentRequestBO.getStatus(id);
            if (status != null) {
                if ("ready".equalsIgnoreCase(status)) {
                    current = 1;
                } else if ("pending".equalsIgnoreCase(status)) {
                    current = 0;
                } else {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Document request status is invalid.");
                }
            }
            if (current == 1) {
                String recipient = documentRequestBO.getemail(documentRequestBO.getmem(id));
                if (recipient != null && !recipient.isBlank()) {
                    try {
                        emailDeliveryService.sendDocumentRequestReady(recipient);
                    } catch (MailException exception) {
                        logger.error("Document-ready email could not be sent for request {}", id, exception);
                        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                                "Document-ready email could not be sent; status was not updated.", exception);
                    }
                }
            }
            UserAppBEAN update = new UserAppBEAN();
            update.setDoc_Id(id);
            update.setStatus(current);
            documentRequestBO.updateAppStatus(update);
        } catch (SQLException exception) {
            logger.error("Document request {} status could not be updated", id, exception);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Document request status could not be updated.", exception);
        }
        return "redirect:/moderation/document-requests";
    }

    @GetMapping({"/moderation/user-requests", "/UserReqDisplaySERVLET", "/UserRequest.jsp"})
    public String userRequests(@SessionAttribute(name = "loginBEAN", required = false) LoginBEAN user,
                               @RequestParam(name = "notice", required = false) String notice,
                               Model model,
                               HttpServletResponse response) {
        requireModerator(user);
        setNoCache(response);
        try {
            List<PendingApplication> requests =
                    memberVerificationService.listPendingApplicationsForModerator(user.getM_id());
            model.addAttribute("userRequests", requests == null ? List.of() : requests);
            model.addAttribute("notice", verificationNotice(notice));
            return "moderation-user-requests";
        } catch (GovernanceException exception) {
            throw toHttpException(exception);
        }
    }

    @PostMapping({"/moderation/user-requests/{tempId}", "/UserRequestServlet"})
    public String decideUserRequest(
            @SessionAttribute(name = "loginBEAN", required = false) LoginBEAN user,
            @RequestParam(name = "tempId", required = false) Integer tempId,
            @RequestParam(name = "tempUID", required = false) Integer legacyTempId,
            @RequestParam(required = false) String decision,
            @RequestParam(required = false) String reason,
            @PathVariable(name = "tempId", required = false) Integer pathTempId,
            HttpServletResponse response) {
        requireModerator(user);
        setNoCache(response);
        Integer id = pathTempId != null ? pathTempId
                : (tempId != null ? tempId : legacyTempId);
        ReviewDecision parsedDecision;
        try {
            parsedDecision = ReviewDecision.parse(decision);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "User request decision is invalid.", exception);
        }
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "User request decision is invalid.");
        }

        VerificationOutcome outcome;
        try {
            outcome = memberVerificationService.castModeratorDecision(
                    id, user.getM_id(), parsedDecision, reason);
        } catch (GovernanceException exception) {
            throw toHttpException(exception);
        }

        if (outcome.activated() && outcome.emailId() != null && outcome.generatedPassword() != null) {
            try {
                emailDeliveryService.sendUserRequestApproval(
                        outcome.emailId(), outcome.emailId(), outcome.generatedPassword());
            } catch (MailException e) {
                logger.error("User-request approval email could not be sent after activation for application {}",
                        id, e);
            }
            return "redirect:/moderation/user-requests?notice=activated";
        }
        if (outcome.resultingStatus() == com.alumni.governance.AccountStatus.INACTIVE) {
            return "redirect:/moderation/user-requests?notice=rejected";
        }
        return "redirect:/moderation/user-requests?notice=recorded";
    }

    @GetMapping({"/moderation/moderator-requests", "/ModeratorReqDisplaySERVLET", "/ModeratorRequest.jsp"})
    public String moderatorRequests(@SessionAttribute(name = "loginBEAN", required = false) LoginBEAN user,
                                    Model model,
                                    HttpServletResponse response) {
        requireModerator(user);
        setNoCache(response);
        try {
            List<ModeratorRequestBean> requests = moderatorRequestBO.DisplayModRequest();
            model.addAttribute("moderatorRequests", requests == null ? List.of() : requests);
            return "moderation-moderator-requests";
        } catch (ClassNotFoundException | SQLException exception) {
            logger.error("Moderator request queue could not be loaded", exception);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Moderator request queue is temporarily unavailable.", exception);
        }
    }

    @PostMapping({"/moderation/moderator-requests/{requestId}",
            "/ModeratorRequestSERVLET"})
    public String decideModeratorRequest(
            @SessionAttribute(name = "loginBEAN", required = false) LoginBEAN user,
            @RequestParam(name = "requestId", required = false) Integer requestId,
            @RequestParam(name = "R_Id", required = false) Integer legacyRequestId,
            @RequestParam(required = false) String decision,
            @RequestParam(required = false) Integer slot,
            @PathVariable(name = "requestId", required = false) Integer pathRequestId,
            HttpServletResponse response) {
        requireModerator(user);
        setNoCache(response);
        throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Only an Administrator may approve or reject moderator appointments.");
    }

    @GetMapping("/moderation/members")
    public String manageableMembers(
            @SessionAttribute(name = "loginBEAN", required = false) LoginBEAN user,
            @RequestParam(name = "notice", required = false) String notice,
            Model model,
            HttpServletResponse response) {
        requireModerator(user);
        setNoCache(response);
        model.addAttribute("members", memberGovernanceService.listActiveMembersForModerator());
        if ("removed".equals(notice)) {
            model.addAttribute("notice", "Member account removed (soft-deleted) and audit event recorded.");
        }
        return "moderation-members";
    }

    @PostMapping("/moderation/members/{memberId}/remove")
    public String removeMember(
            @SessionAttribute(name = "loginBEAN", required = false) LoginBEAN user,
            @PathVariable int memberId,
            @RequestParam(required = false) String reason,
            HttpServletResponse response) {
        requireModerator(user);
        setNoCache(response);
        try {
            memberGovernanceService.removeMemberByModerator(memberId, user.getM_id(), reason);
            return "redirect:/moderation/members?notice=removed";
        } catch (GovernanceException exception) {
            throw toHttpException(exception);
        }
    }

    @GetMapping({"/moderation/reported-users", "/ReportedUserViewSERVLET", "/ReportedUser.jsp"})
    public String reportedUsers(@SessionAttribute(name = "loginBEAN", required = false) LoginBEAN user,
                                Model model,
                                HttpServletResponse response) {
        requireModerator(user);
        setNoCache(response);
        try {
            List<ReportedUserBEAN> reports =
                    reportedUserBO.reportedUserViewBO(user.getB_id(), user.getP_id());
            model.addAttribute("reportedUsers", reports == null ? List.of() : reports);
            return "moderation-reported-users";
        } catch (ClassNotFoundException | SQLException exception) {
            logger.error("Reported-user queue could not be loaded", exception);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Reported-user queue is temporarily unavailable.", exception);
        }
    }

    @PostMapping({"/moderation/reported-users/{memberId}/warning",
            "/ReportedUserWarnSERVLET"})
    public String warnReportedUser(
            @SessionAttribute(name = "loginBEAN", required = false) LoginBEAN user,
            @RequestParam(name = "memberId", required = false) Integer memberId,
            @RequestParam(name = "user", required = false) Integer legacyMemberId,
            @RequestParam(name = "warning", required = false) String warning,
            @RequestParam(name = "warning_msg", required = false) String legacyWarning,
            @RequestParam(name = "warn", required = false) String oldWarning,
            @PathVariable(name = "memberId", required = false) Integer pathMemberId,
            HttpServletResponse response) {
        requireModerator(user);
        setNoCache(response);
        Integer id = pathMemberId != null ? pathMemberId
                : (memberId != null ? memberId : legacyMemberId);
        String text = first(warning, legacyWarning, oldWarning);
        if (id == null || id <= 0 || text == null || text.isBlank() || text.length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Warning details are invalid.");
        }
        try {
            reportedUserBO.reportedUserWarnBO(id, text.trim());
        } catch (ClassNotFoundException | SQLException exception) {
            logger.error("Reported member {} warning could not be saved", id, exception);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Warning could not be saved.", exception);
        }
        return "redirect:/moderation/reported-users";
    }

    private void requireModerator(LoginBEAN user) {
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Authentication is required.");
        }
        if (!memberGovernanceService.isActiveModerator(user.getM_id())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Active moderator access is required.");
        }
    }

    private String first(String first, String second, String third) {
        if (first != null) {
            return first;
        }
        if (second != null) {
            return second;
        }
        return third;
    }

    private void setNoCache(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-cache,no-store,must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setHeader("Expires", "0");
    }

    private ResponseStatusException toHttpException(GovernanceException exception) {
        HttpStatus status = switch (exception.kind()) {
            case BAD_REQUEST -> HttpStatus.BAD_REQUEST;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT -> HttpStatus.CONFLICT;
        };
        return new ResponseStatusException(status, exception.getMessage(), exception);
    }

    private String verificationNotice(String notice) {
        if ("activated".equals(notice)) {
            return "Quorum reached: member account activated.";
        }
        if ("rejected".equals(notice)) {
            return "Two rejections recorded: application marked inactive.";
        }
        if ("recorded".equals(notice)) {
            return "Decision recorded. Application remains pending review.";
        }
        return null;
    }
}
