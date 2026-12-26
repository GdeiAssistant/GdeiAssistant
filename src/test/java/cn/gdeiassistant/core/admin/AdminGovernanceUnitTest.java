package cn.gdeiassistant.core.admin;

import cn.gdeiassistant.common.exception.databaseexception.DataNotExistException;
import cn.gdeiassistant.common.account.AccountClosure;
import cn.gdeiassistant.common.pojo.entity.Announcement;
import cn.gdeiassistant.common.pojo.entity.Authentication;
import cn.gdeiassistant.common.pojo.entity.Email;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.core.admin.controller.AdminController;
import cn.gdeiassistant.core.admin.controller.ModerationReportController;
import cn.gdeiassistant.core.admin.mapper.AdminReportMapper;
import cn.gdeiassistant.core.admin.mapper.AdminRoleMapper;
import cn.gdeiassistant.core.admin.mapper.AdminSanctionMapper;
import cn.gdeiassistant.core.admin.pojo.entity.ContentReportEntity;
import cn.gdeiassistant.core.admin.pojo.entity.UserSanctionEntity;
import cn.gdeiassistant.core.admin.service.AdminAccountContributor;
import cn.gdeiassistant.core.admin.service.AdminReportContentService;
import cn.gdeiassistant.core.admin.service.AdminReportService;
import cn.gdeiassistant.core.admin.service.AdminRoleService;
import cn.gdeiassistant.core.admin.service.AdminSanctionService;
import cn.gdeiassistant.core.authentication.mapper.AuthenticationMapper;
import cn.gdeiassistant.core.authentication.service.AuthenticationAccountContributor;
import cn.gdeiassistant.core.campuscredential.mapper.CampusCredentialConsentMapper;
import cn.gdeiassistant.core.campuscredential.service.CampusCredentialAccountContributor;
import cn.gdeiassistant.core.email.mapper.EmailMapper;
import cn.gdeiassistant.core.email.service.EmailAccountContributor;
import cn.gdeiassistant.core.feedback.mapper.FeedbackMapper;
import cn.gdeiassistant.core.feedback.service.FeedbackAccountContributor;
import cn.gdeiassistant.core.feedback.service.FeedbackService;
import cn.gdeiassistant.core.information.service.announcement.AnnouncementService;
import cn.gdeiassistant.core.logdata.mapper.LogDataMapper;
import cn.gdeiassistant.core.logdata.pojo.entity.AdminAuditLogEntity;
import cn.gdeiassistant.core.logdata.service.AdminAuditLogService;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminGovernanceUnitTest {

    @Test
    void adminRoleServiceMaterializesBootstrapOnceAndAllowsRevocation() {
        AdminRoleMapper mapper = mock(AdminRoleMapper.class);
        when(mapper.countSuperAdmins()).thenReturn(0);
        when(mapper.selectRoleCodesByUsername("root_admin"))
                .thenReturn(List.of("SUPER_ADMIN"))
                .thenReturn(List.of());
        when(mapper.selectRoleCodesByUsername("mod_user")).thenReturn(List.of("moderator"));

        AdminRoleService service = new AdminRoleService(mapper, "root_admin");
        service.bootstrapSuperAdminsOnStartup();
        assertTrue(service.hasAnyRole("root_admin", "OPERATOR"));
        verify(mapper, times(1)).insertUserRole("root_admin", "SUPER_ADMIN", "BOOTSTRAP");
        verify(mapper, times(1)).insertUserRole(AdminRoleService.BOOTSTRAP_MARKER_USER, AdminRoleService.BOOTSTRAP_MARKER_ROLE, "SYSTEM");

        // 撤销或注销后即使新实例重启且 countSuperAdmins==0，因持久化标记已存在也不再重新授权
        when(mapper.countRoleGrant(AdminRoleService.BOOTSTRAP_MARKER_USER, AdminRoleService.BOOTSTRAP_MARKER_ROLE)).thenReturn(1);
        service.revokeRole("root_admin", "super_admin");
        verify(mapper).deleteUserRole("root_admin", "SUPER_ADMIN");
        AdminRoleService restarted = new AdminRoleService(mapper, "root_admin");
        restarted.bootstrapSuperAdminsOnStartup();
        assertFalse(restarted.hasAnyRole("root_admin", "OPERATOR"));
        verify(mapper, times(1)).insertUserRole("root_admin", "SUPER_ADMIN", "BOOTSTRAP");

        assertTrue(service.hasAnyRole("mod_user", "MODERATOR"));
        assertFalse(service.hasAnyRole("mod_user", "OPERATOR"));
        assertFalse(service.hasAnyRole("", "ADMIN"));

        service.grantRole("u1", "operator", "root_admin");
        verify(mapper).insertUserRole("u1", "OPERATOR", "root_admin");
    }

    @Test
    void adminReportServiceSubmitsAndHandlesReports() throws Exception {
        AdminReportMapper mapper = mock(AdminReportMapper.class);
        when(mapper.countByStatus(0)).thenReturn(3);
        when(mapper.updateReportStatus(10L, 1, "admin", "removed")).thenReturn(1);
        when(mapper.selectReportPage(0, 0, 20)).thenReturn(List.of(new ContentReportEntity()));

        AdminReportContentService content = mock(AdminReportContentService.class);
        when(content.resolveVisibleTarget("secret", "42")).thenReturn("42");
        when(content.resolveVisibleTarget("social", "public-1")).thenReturn("stu_social");
        AdminReportService service = new AdminReportService(mapper, content);
        service.submitReport("stu1", "Secret", "42", "SPAM", " ads ");
        service.submitReport("stu1", "social", "public-1", "abuse", " ");
        ArgumentCaptor<ContentReportEntity> stored = ArgumentCaptor.forClass(ContentReportEntity.class);
        verify(mapper, times(2)).insertReport(stored.capture());
        assertEquals("secret", stored.getAllValues().get(0).getModule());
        assertEquals("spam", stored.getAllValues().get(0).getReason());
        assertEquals("ads", stored.getAllValues().get(0).getDetail());
        assertEquals("stu_social", stored.getAllValues().get(1).getTargetId());
        assertNull(stored.getAllValues().get(1).getDetail());

        // A second report of the same content waits for the first one to be handled.
        when(mapper.countPendingByReporter("secret", "42", "stu1")).thenReturn(1);
        service.submitReport("stu1", "secret", "42", "abuse", null);
        verify(mapper, times(2)).insertReport(any(ContentReportEntity.class));

        assertThrows(DataNotExistException.class, () -> service.submitReport("stu1", "secret", "404", "spam", null));
        assertThrows(IllegalArgumentException.class, () -> service.submitReport("stu1", "secret", "42", "boring", null));
        assertEquals(3, service.countPendingReports());
        assertEquals(1, service.queryReports(0, 0, 20).size());

        service.handleReport(10L, 1, "admin", "removed");
        assertThrows(IllegalArgumentException.class, () -> service.submitReport("stu1", "unknown", "1", "spam", null));
        assertThrows(IllegalArgumentException.class, () -> service.handleReport(10L, 9, "admin", "x"));
    }

    @Test
    void adminSanctionServiceHandlesBanMuteAndLift() {
        AdminSanctionMapper mapper = mock(AdminSanctionMapper.class);
        UserCertificateService certService = mock(UserCertificateService.class);
        when(certService.updateAccountStatus("bad_user", "BANNED")).thenReturn(1);
        when(certService.isAccountActive("noisy_user")).thenReturn(true);
        when(mapper.countActiveMute("noisy_user")).thenReturn(1);
        when(mapper.selectSanctions(null, true, 0, 20)).thenReturn(List.of(new UserSanctionEntity()));

        AdminSanctionService service = new AdminSanctionService(mapper, certService);
        UserSanctionEntity ban = service.sanctionUser("bad_user", "BAN", "abuse", "admin");
        assertEquals("BAN", ban.getSanctionType());
        verify(certService).updateAccountStatus("bad_user", "BANNED");

        UserSanctionEntity mute = service.sanctionUser("noisy_user", "MUTE", "spam", "admin");
        assertEquals("MUTE", mute.getSanctionType());
        assertTrue(service.isUserMuted("noisy_user"));
        assertFalse(service.isUserMuted(""));

        service.liftSanction("bad_user");
        verify(certService).updateAccountStatus("bad_user", "ACTIVE");
        assertEquals(1, service.querySanctions(null, true, 0, 20).size());
    }

    @Test
    void adminAndModerationControllersDelegateAndRecordAuditLogs() throws Exception {
        AdminRoleService roleService = mock(AdminRoleService.class);
        AdminReportService reportService = mock(AdminReportService.class);
        AdminSanctionService sanctionService = mock(AdminSanctionService.class);
        FeedbackService feedbackService = mock(FeedbackService.class);
        AnnouncementService announcementService = mock(AnnouncementService.class);
        LogDataMapper logDataMapper = mock(LogDataMapper.class);
        AdminAuditLogService auditLogService = new AdminAuditLogService(logDataMapper);

        when(roleService.getUserRoles("admin1")).thenReturn(List.of("SUPER_ADMIN"));
        when(roleService.getUserRoles("peer_mod")).thenReturn(List.of("MODERATOR"));
        when(roleService.getUserRoles("u2")).thenReturn(List.of());
        when(roleService.hasAnyRole("admin1", "SUPER_ADMIN")).thenReturn(true);
        when(roleService.hasAnyRole("mod1", "SUPER_ADMIN")).thenReturn(false);
        when(reportService.countPendingReports()).thenReturn(2);
        when(feedbackService.countPendingFeedback()).thenReturn(5);
        when(logDataMapper.selectAdminAuditLogPage(0, 20)).thenReturn(List.of(new AdminAuditLogEntity()));
        UserSanctionEntity sanction = new UserSanctionEntity();
        sanction.setSanctionType("BAN");
        when(sanctionService.sanctionUser("u2", "BAN", "spam", "admin1")).thenReturn(sanction);

        AdminController controller = new AdminController(
                roleService, reportService, sanctionService, feedbackService, announcementService, auditLogService);

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setAttribute("user", new User("admin1"));
        req.setRemoteAddr("127.0.0.1");

        assertTrue(controller.getAdminProfile(req).isSuccess());
        assertEquals(2, controller.getDashboardSummary().getData().get("pendingReports"));
        assertTrue(controller.listAnnouncements(0, 20).isSuccess());

        assertTrue(controller.createAnnouncement(req, new AdminController.AnnouncementCreateRequest("Notice", "Body")).isSuccess());
        assertTrue(controller.listFeedback("PENDING", 0, 20).isSuccess());
        assertTrue(controller.replyFeedback(req, 1, new AdminController.FeedbackReplyRequest("RESOLVED", "done")).isSuccess());
        assertTrue(controller.listReports(0, 0, 20).isSuccess());
        assertTrue(controller.handleReport(req, 2L, new AdminController.ReportHandleRequest(1, "removed")).isSuccess());
        assertTrue(controller.getUserRoles("admin1").isSuccess());
        assertTrue(controller.grantRole(req, "u2", new AdminController.RoleGrantRequest("MODERATOR")).isSuccess());
        assertTrue(controller.revokeRole(req, "u2", "MODERATOR").isSuccess());
        assertTrue(controller.listSanctions(null, true, 0, 20).isSuccess());
        assertTrue(controller.sanctionUser(req, "u2", new AdminController.SanctionRequest("BAN", "spam")).isSuccess());
        assertTrue(controller.unsanctionUser(req, "u2").isSuccess());
        assertEquals(1, controller.listAuditLogs(0, 20).getData().size());

        // 禁止自罚/自解封及 MODERATOR 越权处罚 SUPER_ADMIN 或同级管理员（含首尾空格绕过）
        assertThrows(IllegalArgumentException.class,
                () -> controller.sanctionUser(req, "admin1", new AdminController.SanctionRequest("BAN", "self")));
        MockHttpServletRequest modReq = new MockHttpServletRequest();
        modReq.setAttribute("user", new User("mod1"));
        assertThrows(IllegalArgumentException.class,
                () -> controller.sanctionUser(modReq, "admin1", new AdminController.SanctionRequest("BAN", "escalate")));
        assertThrows(IllegalArgumentException.class,
                () -> controller.sanctionUser(modReq, " admin1", new AdminController.SanctionRequest("BAN", "trimmed-bypass")));
        assertThrows(IllegalArgumentException.class,
                () -> controller.sanctionUser(modReq, "peer_mod", new AdminController.SanctionRequest("BAN", "peer")));
        assertThrows(IllegalArgumentException.class,
                () -> controller.unsanctionUser(modReq, "mod1"));
        assertThrows(IllegalArgumentException.class,
                () -> controller.unsanctionUser(modReq, "peer_mod"));

        verify(logDataMapper, atLeast(6)).insertAdminAuditLog(any(AdminAuditLogEntity.class));

        ModerationReportController reportController = new ModerationReportController(reportService);
        assertTrue(reportController.submitReport(req, new ModerationReportController.ReportRequest("topic", "9", "spam", "desc")).isSuccess());
        verify(reportService).submitReport("admin1", "topic", "9", "spam", "desc");
        assertFalse(reportController.submitReport(new MockHttpServletRequest(), new ModerationReportController.ReportRequest("topic", "9", "spam", "desc")).isSuccess());
    }

    @Test
    void accountLifecycleContributorsPurgeSensitiveData() {
        AccountClosure closure = new AccountClosure("u_old", "deleted_001", 10L);

        AuthenticationMapper authMapper = mock(AuthenticationMapper.class);
        when(authMapper.selectAuthentication("u_old")).thenReturn(new Authentication());
        new AuthenticationAccountContributor(authMapper).purge(closure);
        verify(authMapper).deleteAuthentication("u_old");

        EmailMapper emailMapper = mock(EmailMapper.class);
        when(emailMapper.selectEmail("u_old")).thenReturn(new Email());
        new EmailAccountContributor(emailMapper).purge(closure);
        verify(emailMapper).deleteEmail("u_old");

        CampusCredentialConsentMapper consentMapper = mock(CampusCredentialConsentMapper.class);
        new CampusCredentialAccountContributor(consentMapper).purge(closure);
        verify(consentMapper).revokeActiveConsents(eq("u_old"), anyString(), any(Date.class), eq("ACCOUNT_CLOSED"));

        FeedbackMapper feedbackMapper = mock(FeedbackMapper.class);
        new FeedbackAccountContributor(feedbackMapper).purge(closure);
        verify(feedbackMapper).anonymizeByUsername("u_old", "deleted_001");

        AdminRoleMapper roleMapper = mock(AdminRoleMapper.class);
        AdminSanctionMapper sanctionMapper = mock(AdminSanctionMapper.class);
        new AdminAccountContributor(roleMapper, sanctionMapper).purge(closure);
        verify(roleMapper).deleteAllRolesByUsername("u_old");
        verify(sanctionMapper).liftActiveSanctions("u_old");
    }
}
