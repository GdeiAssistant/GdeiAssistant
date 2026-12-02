package cn.gdeiassistant.core.admin.controller;

import cn.gdeiassistant.common.annotation.RequireRole;
import cn.gdeiassistant.common.i18n.Messages;
import cn.gdeiassistant.common.pojo.entity.Announcement;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.pojo.result.DataJsonResult;
import cn.gdeiassistant.common.pojo.result.JsonResult;
import cn.gdeiassistant.common.tools.utils.PageUtils;
import cn.gdeiassistant.core.admin.pojo.entity.ContentReportEntity;
import cn.gdeiassistant.core.admin.pojo.entity.UserSanctionEntity;
import cn.gdeiassistant.core.admin.service.AdminReportService;
import cn.gdeiassistant.core.admin.service.AdminRoleService;
import cn.gdeiassistant.core.admin.service.AdminSanctionService;
import cn.gdeiassistant.core.feedback.pojo.entity.FeedbackEntity;
import cn.gdeiassistant.core.feedback.service.FeedbackService;
import cn.gdeiassistant.core.information.pojo.vo.AnnouncementVO;
import cn.gdeiassistant.core.information.service.announcement.AnnouncementService;
import cn.gdeiassistant.core.logdata.pojo.entity.AdminAuditLogEntity;
import cn.gdeiassistant.core.logdata.service.AdminAuditLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@RequireRole({"SUPER_ADMIN", "ADMIN", "OPERATOR", "MODERATOR"})
@Validated
public class AdminController {

    private final AdminRoleService adminRoleService;
    private final AdminReportService adminReportService;
    private final AdminSanctionService adminSanctionService;
    private final FeedbackService feedbackService;
    private final AnnouncementService announcementService;
    private final AdminAuditLogService adminAuditLogService;

    public AdminController(
            AdminRoleService adminRoleService,
            AdminReportService adminReportService,
            AdminSanctionService adminSanctionService,
            FeedbackService feedbackService,
            AnnouncementService announcementService,
            AdminAuditLogService adminAuditLogService) {
        this.adminRoleService = adminRoleService;
        this.adminReportService = adminReportService;
        this.adminSanctionService = adminSanctionService;
        this.feedbackService = feedbackService;
        this.announcementService = announcementService;
        this.adminAuditLogService = adminAuditLogService;
    }

    public record AnnouncementCreateRequest(
            @NotBlank @Size(max = 50) String title,
            @NotBlank @Size(max = 250) String content
    ) {}

    public record FeedbackReplyRequest(
            @NotBlank @Size(max = 24) String status,
            @NotBlank @Size(max = 500) String replyContent
    ) {}

    public record ReportHandleRequest(
            int status,
            @NotBlank @Size(max = 128) String actionTaken
    ) {}

    public record RoleGrantRequest(
            @NotBlank @Size(max = 32) String roleCode
    ) {}

    public record SanctionRequest(
            @NotBlank @Size(max = 16) String sanctionType,
            @NotBlank @Size(max = 255) String reason
    ) {}

    private String currentOperator(HttpServletRequest request) {
        User user = (User) request.getAttribute("user");
        return user != null ? user.getUsername() : "unknown";
    }

    private String clientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        if (remoteAddr == null || remoteAddr.isBlank()) {
            return "unknown";
        }
        String trimmed = remoteAddr.trim();
        return trimmed.length() > 64 ? trimmed.substring(0, 64) : trimmed;
    }

    @GetMapping("/me")
    public DataJsonResult<Map<String, Object>> getAdminProfile(HttpServletRequest request) {
        String operator = currentOperator(request);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("username", operator);
        data.put("roles", adminRoleService.getUserRoles(operator));
        return new DataJsonResult<>(true, data);
    }

    @GetMapping("/dashboard")
    public DataJsonResult<Map<String, Object>> getDashboardSummary() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("pendingReports", adminReportService.countPendingReports());
        data.put("pendingFeedback", feedbackService.countPendingFeedback());
        return new DataJsonResult<>(true, data);
    }

    @GetMapping("/announcements")
    public DataJsonResult<List<AnnouncementVO>> listAnnouncements(
            @RequestParam(value = "start", defaultValue = "0") int start,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        int safeStart = PageUtils.requireNonNegativeStart(start);
        int safeSize = PageUtils.normalizePageSize(safeStart, size);
        return new DataJsonResult<>(true, announcementService.queryAnnouncementPage(safeStart, safeSize));
    }

    @RequireRole({"SUPER_ADMIN", "OPERATOR"})
    @PostMapping("/announcements")
    public JsonResult createAnnouncement(
            HttpServletRequest request,
            @RequestBody @Validated AnnouncementCreateRequest body) {
        Announcement announcement = new Announcement();
        announcement.setTitle(body.title().trim());
        announcement.setContent(body.content().trim());
        announcementService.saveAnnouncement(announcement);
        adminAuditLogService.record(
                currentOperator(request),
                "CREATE_ANNOUNCEMENT",
                "announcement",
                announcement.getTitle(),
                "发布全站公告",
                clientIp(request)
        );
        return new JsonResult(true);
    }

    @GetMapping("/feedback")
    public DataJsonResult<List<FeedbackEntity>> listFeedback(
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "start", defaultValue = "0") int start,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        int safeStart = PageUtils.requireNonNegativeStart(start);
        int safeSize = PageUtils.normalizePageSize(safeStart, size);
        return new DataJsonResult<>(true, feedbackService.queryAdminFeedbackPage(status, safeStart, safeSize));
    }

    @RequireRole({"SUPER_ADMIN", "OPERATOR", "MODERATOR"})
    @PostMapping("/feedback/{id}/reply")
    public JsonResult replyFeedback(
            HttpServletRequest request,
            @PathVariable("id") int id,
            @RequestBody @Validated FeedbackReplyRequest body) {
        String operator = currentOperator(request);
        feedbackService.replyFeedback(id, body.status(), operator, body.replyContent());
        adminAuditLogService.record(
                operator,
                "REPLY_FEEDBACK",
                "feedback",
                String.valueOf(id),
                body.status(),
                clientIp(request)
        );
        return new JsonResult(true);
    }

    @GetMapping("/reports")
    public DataJsonResult<List<ContentReportEntity>> listReports(
            @RequestParam(value = "status", required = false) Integer status,
            @RequestParam(value = "start", defaultValue = "0") int start,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        int safeStart = PageUtils.requireNonNegativeStart(start);
        int safeSize = PageUtils.normalizePageSize(safeStart, size);
        return new DataJsonResult<>(true, adminReportService.queryReports(status, safeStart, safeSize));
    }

    @RequireRole({"SUPER_ADMIN", "MODERATOR"})
    @PostMapping("/reports/{id}/handle")
    public JsonResult handleReport(
            HttpServletRequest request,
            @PathVariable("id") long id,
            @RequestBody @Validated ReportHandleRequest body) {
        String operator = currentOperator(request);
        adminReportService.handleReport(id, body.status(), operator, body.actionTaken());
        adminAuditLogService.record(
                operator,
                "HANDLE_REPORT",
                "moderation",
                String.valueOf(id),
                body.actionTaken(),
                clientIp(request)
        );
        return new JsonResult(true);
    }

    @RequireRole({"SUPER_ADMIN"})
    @GetMapping("/users/{username}/roles")
    public DataJsonResult<List<String>> getUserRoles(@PathVariable("username") String username) {
        return new DataJsonResult<>(true, adminRoleService.getUserRoles(username));
    }

    @RequireRole({"SUPER_ADMIN"})
    @PostMapping("/users/{username}/roles")
    public JsonResult grantRole(
            HttpServletRequest request,
            @PathVariable("username") String username,
            @RequestBody @Validated RoleGrantRequest body) {
        String operator = currentOperator(request);
        String roleCode = body.roleCode().trim().toUpperCase();
        adminRoleService.grantRole(username, roleCode, operator);
        adminAuditLogService.record(
                operator,
                "GRANT_ROLE",
                "user_role",
                username,
                roleCode,
                clientIp(request)
        );
        return new JsonResult(true);
    }

    @RequireRole({"SUPER_ADMIN"})
    @DeleteMapping("/users/{username}/roles/{roleCode}")
    public JsonResult revokeRole(
            HttpServletRequest request,
            @PathVariable("username") String username,
            @PathVariable("roleCode") String roleCode) {
        String operator = currentOperator(request);
        adminRoleService.revokeRole(username, roleCode);
        adminAuditLogService.record(
                operator,
                "REVOKE_ROLE",
                "user_role",
                username,
                roleCode.trim().toUpperCase(),
                clientIp(request)
        );
        return new JsonResult(true);
    }

    @GetMapping("/users/sanctions")
    public DataJsonResult<List<UserSanctionEntity>> listSanctions(
            @RequestParam(value = "username", required = false) String username,
            @RequestParam(value = "activeOnly", required = false) Boolean activeOnly,
            @RequestParam(value = "start", defaultValue = "0") int start,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        int safeStart = PageUtils.requireNonNegativeStart(start);
        int safeSize = PageUtils.normalizePageSize(safeStart, size);
        return new DataJsonResult<>(true, adminSanctionService.querySanctions(username, activeOnly, safeStart, safeSize));
    }

    private String validateSanctionTarget(String operator, String rawUsername) {
        String targetUsername = rawUsername == null ? "" : rawUsername.trim();
        if (targetUsername.isEmpty() || operator.equals(targetUsername)) {
            throw new IllegalArgumentException(Messages.get("request.invalid"));
        }
        List<String> targetRoles = adminRoleService.getUserRoles(targetUsername);
        if (targetRoles.contains(AdminRoleService.ROLE_SUPER_ADMIN)) {
            throw new IllegalArgumentException(Messages.get("request.invalid"));
        }
        boolean operatorIsSuperAdmin = adminRoleService.hasAnyRole(operator, AdminRoleService.ROLE_SUPER_ADMIN);
        if (!targetRoles.isEmpty() && !operatorIsSuperAdmin) {
            throw new IllegalArgumentException(Messages.get("request.invalid"));
        }
        return targetUsername;
    }

    @RequireRole({"SUPER_ADMIN", "MODERATOR"})
    @PostMapping("/users/{username}/sanction")
    public DataJsonResult<UserSanctionEntity> sanctionUser(
            HttpServletRequest request,
            @PathVariable("username") String username,
            @RequestBody @Validated SanctionRequest body) {
        String operator = currentOperator(request);
        String targetUsername = validateSanctionTarget(operator, username);
        UserSanctionEntity entity = adminSanctionService.sanctionUser(
                targetUsername, body.sanctionType(), body.reason(), operator
        );
        adminAuditLogService.record(
                operator,
                "SANCTION_USER_" + entity.getSanctionType(),
                "user",
                targetUsername,
                body.reason(),
                clientIp(request)
        );
        return new DataJsonResult<>(true, entity);
    }

    @RequireRole({"SUPER_ADMIN", "MODERATOR"})
    @PostMapping("/users/{username}/unsanction")
    public JsonResult unsanctionUser(
            HttpServletRequest request,
            @PathVariable("username") String username) {
        String operator = currentOperator(request);
        String targetUsername = validateSanctionTarget(operator, username);
        adminSanctionService.liftSanction(targetUsername);
        adminAuditLogService.record(
                operator,
                "UNSANCTION_USER",
                "user",
                targetUsername,
                "解除账号处罚",
                clientIp(request)
        );
        return new JsonResult(true);
    }

    @GetMapping("/audit-logs")
    public DataJsonResult<List<AdminAuditLogEntity>> listAuditLogs(
            @RequestParam(value = "start", defaultValue = "0") int start,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        int safeStart = PageUtils.requireNonNegativeStart(start);
        int safeSize = PageUtils.normalizePageSize(safeStart, size);
        return new DataJsonResult<>(true, adminAuditLogService.queryPage(safeStart, safeSize));
    }
}
