package com.alumni.web;

import com.alumni.admin.bo.UserAppBO;
import com.alumni.beans.DocRequestAppBean;
import com.alumni.beans.LoginBEAN;
import com.alumni.beans.RepotUserBEAN;
import com.alumni.bo.DocRequestAppBO;
import com.alumni.bo.SendRequestTobecomeModBO;
import com.alumni.bo.StudentBO;
import com.alumni.governance.AccountStatus;
import com.alumni.governance.GovernanceException;
import com.alumni.governance.MemberGovernanceService;
import com.alumni.service.EmailDeliveryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mail.MailSendException;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class CommunityFlowTests {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DocRequestAppBO docRequestBO;

    @MockitoBean
    private SendRequestTobecomeModBO moderatorRequestBO;

    @MockitoBean
    private StudentBO studentBO;

    @MockitoBean
    private UserAppBO userAppBO;

    @MockitoBean
    private EmailDeliveryService emailDeliveryService;

    @MockitoBean
    private MemberGovernanceService memberGovernanceService;

    @BeforeEach
    void stubActiveMember() {
        when(memberGovernanceService.findAccountState(anyInt())).thenReturn(java.util.Optional.of(
                new MemberGovernanceService.AccountState(AccountStatus.ACTIVE, null)));
    }

    @Test
    void anonymousCommunityRequestsRedirectToLogin() throws Exception {
        mockMvc.perform(get("/document-request"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?validation=2"));
        verify(docRequestBO, never()).DocRequest(any(DocRequestAppBean.class), anyInt(), isNull());
    }

    @Test
    void documentRequestUsesAuthenticatedMemberId() throws Exception {
        when(docRequestBO.DocRequest(any(DocRequestAppBean.class), eq(7), isNull())).thenReturn(1);
        when(userAppBO.getemail(7)).thenReturn("member@example.com");

        mockMvc.perform(post("/DocRequestAppSERVLET")
                .session(session(authenticatedMember(7)))
                .param("subject", "Degree certificate")
                .param("description", "Please prepare my degree certificate.")
                .param("memberId", "99"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/document-request?status=sent"));

        org.mockito.ArgumentCaptor<DocRequestAppBean> captor =
                org.mockito.ArgumentCaptor.forClass(DocRequestAppBean.class);
        verify(docRequestBO).DocRequest(captor.capture(), eq(7), isNull());
        verify(emailDeliveryService).sendDocumentRequestReceived("member@example.com");
        org.junit.jupiter.api.Assertions.assertEquals("Degree certificate", captor.getValue().getSubject());
    }

    @Test
    void documentRequestMailFailureRedirectsWithExplicitNotice() throws Exception {
        when(docRequestBO.DocRequest(any(DocRequestAppBean.class), eq(7), isNull())).thenReturn(1);
        when(userAppBO.getemail(7)).thenReturn("member@example.com");
        org.mockito.Mockito.doThrow(new MailSendException("SMTP down"))
                .when(emailDeliveryService).sendDocumentRequestReceived("member@example.com");

        mockMvc.perform(post("/document-request")
                .session(session(authenticatedMember(7)))
                .param("subject", "Degree certificate")
                .param("description", "Please prepare my degree certificate."))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/document-request?status=sent-email-failed"));

        mockMvc.perform(get("/document-request")
                .session(session(authenticatedMember(7)))
                .param("status", "sent-email-failed"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "confirmation email could not be delivered")));
    }

    @Test
    void invalidDocumentRequestDoesNotReachPersistence() throws Exception {
        mockMvc.perform(post("/document-request")
                .session(session(authenticatedMember(7)))
                .param("subject", "")
                .param("description", ""))
                .andExpect(status().isBadRequest());

        verify(docRequestBO, never()).DocRequest(any(DocRequestAppBean.class), anyInt(), isNull());
        verify(emailDeliveryService, never()).sendDocumentRequestReceived(any());
    }

    @Test
    void moderatorRequestDuplicatesRedirectToExistingNotice() throws Exception {
        org.mockito.Mockito.doThrow(new GovernanceException(
                        GovernanceException.Kind.CONFLICT, "Already pending"))
                .when(memberGovernanceService).submitModeratorAppointmentRequest(7);

        mockMvc.perform(post("/SendRequestToBecomeMod")
                .session(session(authenticatedMember(7))))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/profileSERVLET?flag=1"));
    }

    @Test
    void memberCanSubmitModeratorRequestOnce() throws Exception {
        mockMvc.perform(post("/moderator-request")
                .session(session(authenticatedMember(7))))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/profileSERVLET?flag=2"));

        verify(memberGovernanceService).submitModeratorAppointmentRequest(7);
    }

    @Test
    void memberCanReportAnotherMember() throws Exception {
        when(studentBO.checkReportedUser(any(RepotUserBEAN.class))).thenReturn(0);
        when(studentBO.checkReporterUser(any(RepotUserBEAN.class))).thenReturn(0);

        mockMvc.perform(post("/ReportstudentSERVLET")
                .session(session(authenticatedMember(7)))
                .param("id", "9")
                .param("msg", "Inappropriate behavior"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/StudentSERVLET?id=9&flag=2"));

        verify(studentBO).reportStudent(
                org.mockito.ArgumentMatchers.argThat(report ->
                        report.getReportedId() == 9
                                && report.getReporterId() == 7
                                && "Inappropriate behavior".equals(report.getIssuMsg())));
    }

    @Test
    void memberCannotReportSelf() throws Exception {
        mockMvc.perform(post("/members/report")
                .session(session(authenticatedMember(7)))
                .param("reportedId", "7")
                .param("message", "Self report"))
                .andExpect(status().isBadRequest());

        verify(studentBO, never()).reportStudent(any());
    }

    private LoginBEAN authenticatedMember(int memberId) {
        LoginBEAN user = new LoginBEAN();
        user.setM_id(memberId);
        user.setUserName("member-" + memberId);
        return user;
    }

    private MockHttpSession session(LoginBEAN user) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginBEAN", user);
        return session;
    }
}
