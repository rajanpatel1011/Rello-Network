package com.alumni.admin.web;

import com.alumni.admin.beans.AdminLoginBEAN;
import com.alumni.admin.beans.InitBEAN;
import com.alumni.admin.beans.InitModBEAN;
import com.alumni.admin.beans.UserAppBEAN;
import com.alumni.admin.bo.InitModBO;
import com.alumni.admin.bo.InitUserBO;
import com.alumni.admin.bo.UserAppBO;
import com.alumni.admin.bo.BranchBO;
import com.alumni.admin.bo.PassoutYearBO;
import com.alumni.beans.BranchDrpBEAN;
import com.alumni.beans.PassoutYrDrpBEAN;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.server.ResponseStatusException;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Date;
import java.util.List;
import java.util.Locale;

@Controller
public class AdminQueueController {
    private static final Logger logger = LoggerFactory.getLogger(AdminQueueController.class);

    private final UserAppBO userAppBO;
    private final InitUserBO initUserBO;
    private final InitModBO initModBO;
    private final BranchBO branchBO;
    private final PassoutYearBO passoutYearBO;
    private final EmailDeliveryService emailDeliveryService;
    private final MemberVerificationService memberVerificationService;
    private final MemberGovernanceService memberGovernanceService;

    public AdminQueueController(UserAppBO userAppBO,
                                InitUserBO initUserBO,
                                InitModBO initModBO,
                                BranchBO branchBO,
                                PassoutYearBO passoutYearBO,
                                EmailDeliveryService emailDeliveryService,
                                MemberVerificationService memberVerificationService,
                                MemberGovernanceService memberGovernanceService) {
        this.userAppBO = userAppBO;
        this.initUserBO = initUserBO;
        this.initModBO = initModBO;
        this.branchBO = branchBO;
        this.passoutYearBO = passoutYearBO;
        this.emailDeliveryService = emailDeliveryService;
        this.memberVerificationService = memberVerificationService;
        this.memberGovernanceService = memberGovernanceService;
    }

    @GetMapping({"/admin/user-applications", "/UserAppDiaplySERVLET"})
    public String userApplications(
            @SessionAttribute(name = "adminloginBEAN", required = false) AdminLoginBEAN admin,
            Model model,
            HttpServletResponse response) {
        requireAdmin(admin);
        setNoCache(response);
        try {
            List<UserAppBEAN> applications = userAppBO.displayApp();
            model.addAttribute("applications", applications == null ? List.of() : applications);
            return "admin-user-applications";
        } catch (SQLException exception) {
            logger.error("User application queue could not be loaded", exception);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "User application queue is temporarily unavailable.", exception);
        }
    }

    @PostMapping({"/admin/user-applications/{applicationId}/status",
            "/UpdateUserAppSERVLET"})
    public String updateUserApplicationStatus(
            @SessionAttribute(name = "adminloginBEAN", required = false) AdminLoginBEAN admin,
            @PathVariable(name = "applicationId", required = false) Integer pathId,
            @RequestParam(name = "applicationId", required = false) Integer applicationId,
            @RequestParam(name = "result", required = false) Integer legacyId,
            @RequestParam(name = "status", required = false) String status,
            HttpServletResponse response) {
        requireAdmin(admin);
        setNoCache(response);
        Integer id = pathId != null ? pathId
                : (applicationId != null ? applicationId : legacyId);
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "User application ID is required.");
        }
        try {
            int currentStatus = userAppBO.getStatus(id);
            if (status != null) {
                if ("ready".equalsIgnoreCase(status)) {
                    currentStatus = 1;
                } else if ("pending".equalsIgnoreCase(status)) {
                    currentStatus = 0;
                } else {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Application status is invalid.");
                }
            }
            if (currentStatus == 1) {
                String recipient = userAppBO.getemail(userAppBO.getmem(id));
                if (recipient != null && !recipient.isBlank()) {
                    try {
                        emailDeliveryService.sendDocumentRequestReady(recipient);
                    } catch (MailException exception) {
                        logger.error("Document-ready email could not be sent for application {}", id, exception);
                        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                                "Document-ready email could not be sent; status was not updated.", exception);
                    }
                }
            }
            UserAppBEAN update = new UserAppBEAN();
            update.setDoc_Id(id);
            update.setStatus(currentStatus);
            userAppBO.updateAppStatus(update);
        } catch (SQLException exception) {
            logger.error("User application {} status could not be updated", id, exception);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "User application status could not be updated.", exception);
        }
        return "redirect:/admin/user-applications";
    }

    @PostMapping({"/admin/user-applications/{applicationId}/delete",
            "/DeleteUserAppSERVLET"})
    public String deleteUserApplication(
            @SessionAttribute(name = "adminloginBEAN", required = false) AdminLoginBEAN admin,
            @PathVariable(name = "applicationId", required = false) Integer pathId,
            @RequestParam(name = "applicationId", required = false) Integer applicationId,
            @RequestParam(name = "result", required = false) Integer legacyId,
            HttpServletResponse response) {
        requireAdmin(admin);
        setNoCache(response);
        Integer id = pathId != null ? pathId
                : (applicationId != null ? applicationId : legacyId);
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "User application ID is required.");
        }
        try {
            userAppBO.deleteApp(id);
        } catch (SQLException exception) {
            logger.error("User application {} could not be deleted", id, exception);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "User application could not be deleted.", exception);
        }
        return "redirect:/admin/user-applications";
    }

    @GetMapping({"/admin/initial-users", "/admin/initUser.jsp"})
    public String initialUserForm(
            @SessionAttribute(name = "adminloginBEAN", required = false) AdminLoginBEAN admin,
            @RequestParam(name = "notice", required = false) String notice,
            Model model,
            HttpServletResponse response) {
        requireAdmin(admin);
        setNoCache(response);
        try {
            populateInitialUserOptions(model);
            if ("created".equals(notice)) {
                model.addAttribute("notice", "Initial user created successfully.");
            }
            return "admin-initial-users";
        } catch (SQLException exception) {
            logger.error("Initial-user form options could not be loaded", exception);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Initial-user form is temporarily unavailable.", exception);
        }
    }

    @PostMapping({"/admin/initial-users", "/InitUserSERVLET"})
    public String addInitialUser(
            @SessionAttribute(name = "adminloginBEAN", required = false) AdminLoginBEAN admin,
            @RequestParam(required = false) String uid,
            @RequestParam(required = false) String pwd,
            @RequestParam(required = false) String cpwd,
            @RequestParam(required = false) String fname,
            @RequestParam(required = false) String lname,
            @RequestParam(required = false) String gender,
            @RequestParam(required = false) String dob,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) Integer branch,
            @RequestParam(name = "inputPassyr", required = false) Integer passoutYear,
            @RequestParam(required = false) String enrno,
            Model model,
            HttpServletResponse response) {
        requireAdmin(admin);
        setNoCache(response);
        if (uid == null || uid.isBlank() || uid.length() > 50
                || pwd == null || pwd.isBlank() || pwd.length() > 50
                || !pwd.equals(cpwd)
                || fname == null || fname.isBlank() || fname.length() > 50
                || lname == null || lname.isBlank() || lname.length() > 50
                || dob == null || dob.isBlank()
                || email == null || email.isBlank() || email.length() > 50
                || branch == null || branch <= 0
                || passoutYear == null || passoutYear <= 0
                || enrno == null || enrno.isBlank() || enrno.length() > 50) {
            return renderInitialUserFormError(model, response,
                    "Complete all fields and ensure the passwords match.");
        }
        if (gender == null || (!"m".equalsIgnoreCase(gender.trim())
                && !"f".equalsIgnoreCase(gender.trim()))) {
            return renderInitialUserFormError(model, response, "Choose Male or Female for gender.");
        }

        InitBEAN user = new InitBEAN();
        user.setUID(uid.trim());
        user.setPwd(pwd);
        user.setFname(fname.trim());
        user.setLname(lname.trim());
        user.setGender(gender.trim().toLowerCase(Locale.ROOT));
        user.setEmailId(email.trim());
        user.setBranch(branch);
        user.setPassyear(passoutYear);
        user.setEnrNo(enrno.trim());
        try {
            user.setDob(Date.from(LocalDate.parse(dob).atStartOfDay(ZoneId.systemDefault()).toInstant()));
        } catch (DateTimeParseException exception) {
            return renderInitialUserFormError(model, response, "Enter a valid date of birth.");
        }
        try {
            InitBEAN result = initUserBO.adduser(user);
            if (result == null || result.getSuccess() == null || !result.getSuccess()) {
                return renderInitialUserFormError(model, response,
                        "The user could not be created. Check the submitted values and try again.");
            }
            if (result.getMemberId() != null) {
                memberVerificationService.recordInitialUserCreation(
                        admin.getId(), result.getMemberId(), "Initial user provisioned by administrator");
            }
        } catch (SQLException exception) {
            logger.error("Initial user could not be created", exception);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Initial user could not be created.", exception);
        }
        return "redirect:/admin/initial-users?notice=created";
    }

    private void populateInitialUserOptions(Model model) throws SQLException {
        List<BranchDrpBEAN> branches = branchBO.listBranches();
        List<PassoutYrDrpBEAN> years = passoutYearBO.listYears();
        model.addAttribute("branches", branches == null ? List.of() : branches);
        model.addAttribute("years", years == null ? List.of() : years);
    }

    private String renderInitialUserFormError(Model model, HttpServletResponse response, String message) {
        model.addAttribute("error", message);
        response.setStatus(HttpStatus.BAD_REQUEST.value());
        try {
            populateInitialUserOptions(model);
        } catch (SQLException exception) {
            logger.error("Initial-user form options could not be loaded after validation failed", exception);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Initial-user form is temporarily unavailable.", exception);
        }
        return "admin-initial-users";
    }

    @GetMapping({"/admin/initial-moderators", "/InitModDisplaySERVLET", "/admin/initMod.jsp"})
    public String initialModerators(
            @SessionAttribute(name = "adminloginBEAN", required = false) AdminLoginBEAN admin,
            Model model,
            HttpServletResponse response) {
        requireAdmin(admin);
        setNoCache(response);
        try {
            List<InitModBEAN> candidates = initModBO.getIntUserList();
            model.addAttribute("candidates", candidates == null ? List.of() : candidates);
            return "admin-initial-moderators";
        } catch (SQLException exception) {
            logger.error("Initial moderator queue could not be loaded", exception);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Initial moderator queue is temporarily unavailable.", exception);
        }
    }

    @PostMapping({"/admin/initial-moderators/{memberId}",
            "/BecomemInitModSERVLET"})
    public String promoteInitialModerator(
            @SessionAttribute(name = "adminloginBEAN", required = false) AdminLoginBEAN admin,
            @PathVariable(name = "memberId", required = false) Integer pathMemberId,
            @RequestParam(name = "memberId", required = false) Integer memberId,
            @RequestParam(name = "flag", required = false) Integer legacyMemberId,
            @RequestParam(name = "reason", required = false) String reason,
            HttpServletResponse response) {
        requireAdmin(admin);
        setNoCache(response);
        Integer id = pathMemberId != null ? pathMemberId
                : (memberId != null ? memberId : legacyMemberId);
        if (id == null || id <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Member ID is required.");
        }
        String auditReason = reason == null || reason.isBlank()
                ? "Initial moderator appointment by administrator"
                : reason.trim();
        try {
            memberGovernanceService.appointModerator(id, admin.getId(), auditReason);
            memberGovernanceService.clearInitialModeratorQueueEntry(id);
        } catch (GovernanceException exception) {
            throw toHttpException(exception);
        }
        return "redirect:/admin/initial-moderators?notice=promoted";
    }

    @PostMapping("/admin/initial-moderators/{memberId}/delete")
    public String deleteInitialModeratorCandidate(
            @SessionAttribute(name = "adminloginBEAN", required = false) AdminLoginBEAN admin,
            @PathVariable int memberId,
            @RequestParam(name = "reason", required = false) String reason,
            HttpServletResponse response) {
        requireAdmin(admin);
        setNoCache(response);
        if (memberId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Member ID is required.");
        }
        try {
            memberGovernanceService.removeFromInitialModeratorQueue(memberId, admin.getId(), reason);
        } catch (GovernanceException exception) {
            throw toHttpException(exception);
        }
        return "redirect:/admin/initial-moderators?notice=deleted";
    }

    @PostMapping("/admin/governance/appointments/{requestId}/delete")
    public String deleteAppointmentRequest(
            @SessionAttribute(name = "adminloginBEAN", required = false) AdminLoginBEAN admin,
            @PathVariable long requestId,
            @RequestParam(name = "reason", required = false) String reason,
            HttpServletResponse response) {
        requireAdmin(admin);
        setNoCache(response);
        try {
            memberGovernanceService.deleteAppointmentRequest(requestId, admin.getId(), reason);
            return "redirect:/admin/governance?notice=updated";
        } catch (GovernanceException exception) {
            throw toHttpException(exception);
        }
    }

    @PostMapping("/admin/member-verifications/{applicationId}/delete")
    public String deleteMemberVerification(
            @SessionAttribute(name = "adminloginBEAN", required = false) AdminLoginBEAN admin,
            @PathVariable int applicationId,
            @RequestParam(name = "reason", required = false) String reason,
            HttpServletResponse response) {
        requireAdmin(admin);
        setNoCache(response);
        if (applicationId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Application ID is required.");
        }
        try {
            memberVerificationService.deleteApplicationByAdmin(applicationId, admin.getId(), reason);
            return "redirect:/admin/member-verifications?notice=deleted";
        } catch (GovernanceException exception) {
            throw toHttpException(exception);
        }
    }

    @GetMapping("/admin/governance")
    public String governanceOverview(
            @SessionAttribute(name = "adminloginBEAN", required = false) AdminLoginBEAN admin,
            @RequestParam(name = "notice", required = false) String notice,
            Model model,
            HttpServletResponse response) {
        requireAdmin(admin);
        setNoCache(response);
        model.addAttribute("appointments", memberGovernanceService.listAppointmentRequests());
        model.addAttribute("members", memberGovernanceService.listMembersForAdmin());
        model.addAttribute("auditEvents", memberGovernanceService.listAuditEvents(50));
        if ("updated".equals(notice)) {
            model.addAttribute("notice", "Governance change recorded and audited.");
        }
        return "admin-governance";
    }

    @PostMapping("/admin/governance/appointments/{requestId}")
    public String decideAppointment(
            @SessionAttribute(name = "adminloginBEAN", required = false) AdminLoginBEAN admin,
            @PathVariable long requestId,
            @RequestParam(required = false) String decision,
            @RequestParam(required = false) String reason,
            HttpServletResponse response) {
        requireAdmin(admin);
        setNoCache(response);
        boolean approve;
        if ("approve".equalsIgnoreCase(decision)) {
            approve = true;
        } else if ("reject".equalsIgnoreCase(decision)) {
            approve = false;
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Decision must be approve or reject.");
        }
        try {
            memberGovernanceService.decideModeratorAppointment(requestId, admin.getId(), approve, reason);
            return "redirect:/admin/governance?notice=updated";
        } catch (GovernanceException exception) {
            throw toHttpException(exception);
        }
    }

    @PostMapping("/admin/governance/members/{memberId}/moderator")
    public String updateModeratorRole(
            @SessionAttribute(name = "adminloginBEAN", required = false) AdminLoginBEAN admin,
            @PathVariable int memberId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String reason,
            HttpServletResponse response) {
        requireAdmin(admin);
        setNoCache(response);
        try {
            if ("appoint".equalsIgnoreCase(action)) {
                memberGovernanceService.appointModerator(memberId, admin.getId(), reason);
            } else if ("revoke".equalsIgnoreCase(action)) {
                memberGovernanceService.revokeModerator(memberId, admin.getId(), reason);
            } else {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Action must be appoint or revoke.");
            }
            return "redirect:/admin/governance?notice=updated";
        } catch (GovernanceException exception) {
            throw toHttpException(exception);
        }
    }

    @PostMapping("/admin/governance/members/{memberId}/status")
    public String updateMemberStatus(
            @SessionAttribute(name = "adminloginBEAN", required = false) AdminLoginBEAN admin,
            @PathVariable int memberId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String reason,
            HttpServletResponse response) {
        requireAdmin(admin);
        setNoCache(response);
        AccountStatus target;
        try {
            target = AccountStatus.valueOf(status == null ? "" : status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid account status.", exception);
        }
        try {
            memberGovernanceService.changeAccountStatusByAdmin(memberId, admin.getId(), target, reason);
            return "redirect:/admin/governance?notice=updated";
        } catch (GovernanceException exception) {
            throw toHttpException(exception);
        }
    }

    @GetMapping("/admin/member-verifications")
    public String memberVerifications(
            @SessionAttribute(name = "adminloginBEAN", required = false) AdminLoginBEAN admin,
            @RequestParam(name = "notice", required = false) String notice,
            Model model,
            HttpServletResponse response) {
        requireAdmin(admin);
        setNoCache(response);
        List<PendingApplication> applications = memberVerificationService.listApplicationsForAdmin();
        model.addAttribute("applications", applications == null ? List.of() : applications);
        if ("approved".equals(notice)) {
            model.addAttribute("notice", "Override recorded: member account activated.");
        } else if ("rejected".equals(notice)) {
            model.addAttribute("notice", "Override recorded: application marked inactive.");
        } else if ("deleted".equals(notice)) {
            model.addAttribute("notice", "User verification request deleted.");
        }
        return "admin-member-verifications";
    }

    @PostMapping("/admin/member-verifications/{applicationId}/override")
    public String overrideMemberVerification(
            @SessionAttribute(name = "adminloginBEAN", required = false) AdminLoginBEAN admin,
            @PathVariable int applicationId,
            @RequestParam(required = false) String decision,
            @RequestParam(required = false) String reason,
            HttpServletResponse response) {
        requireAdmin(admin);
        setNoCache(response);
        if (applicationId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Application ID is required.");
        }
        ReviewDecision parsedDecision;
        try {
            parsedDecision = ReviewDecision.parse(decision);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Override decision is invalid.", exception);
        }
        VerificationOutcome outcome;
        try {
            outcome = memberVerificationService.adminOverride(
                    applicationId, admin.getId(), parsedDecision, reason);
        } catch (GovernanceException exception) {
            throw toHttpException(exception);
        }
        if (outcome.activated() && outcome.emailId() != null && outcome.generatedPassword() != null) {
            try {
                emailDeliveryService.sendUserRequestApproval(
                        outcome.emailId(), outcome.emailId(), outcome.generatedPassword());
            } catch (MailException exception) {
                logger.error("Override approval email could not be sent for application {}",
                        applicationId, exception);
            }
            return "redirect:/admin/member-verifications?notice=approved";
        }
        return "redirect:/admin/member-verifications?notice=rejected";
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

    private void requireAdmin(AdminLoginBEAN admin) {
        if (admin == null || !admin.isLoggedin()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Administrator authentication is required.");
        }
    }

    private void setNoCache(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-cache,no-store,must-revalidate");
        response.setHeader("Pragma", "no-cache");
        response.setHeader("Expires", "0");
    }
}
