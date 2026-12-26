package com.alumni.governance;

import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.alumni.beans.LoginBEAN;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Re-validates authenticated member/moderator sessions against the Phase A
 * database state on every request. Inactive/removed/deleted accounts lose their
 * session immediately; revoked moderators have their session role refreshed to 0.
 */
@Component
public class SessionGovernanceInterceptor implements HandlerInterceptor {
    private final MemberGovernanceService governanceService;

    public SessionGovernanceInterceptor(MemberGovernanceService governanceService) {
        this.governanceService = governanceService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return true;
        }
        Object attribute = session.getAttribute("loginBEAN");
        if (!(attribute instanceof LoginBEAN user)) {
            return true;
        }

        Optional<MemberGovernanceService.AccountState> stateOpt =
                governanceService.findAccountState(user.getM_id());
        if (stateOpt.isEmpty() || stateOpt.get().accountStatus() != AccountStatus.ACTIVE) {
            session.invalidate();
            String path = request.getRequestURI();
            if (path.startsWith("/moderation") || "POST".equalsIgnoreCase(request.getMethod())) {
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Account is no longer active.");
            } else {
                response.sendRedirect(request.getContextPath() + "/login?validation=1");
            }
            return false;
        }

        // Refresh moderator privilege strictly from the Phase A assignment table.
        user.setRole(stateOpt.get().effectiveRole());
        session.setAttribute("loginBEAN", user);
        return true;
    }
}
