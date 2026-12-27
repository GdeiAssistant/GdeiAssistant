package cn.gdeiassistant.core.admin.controller;

import cn.gdeiassistant.common.annotation.RateLimit;
import cn.gdeiassistant.common.exception.databaseexception.DataNotExistException;
import cn.gdeiassistant.common.i18n.Messages;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.pojo.result.JsonResult;
import cn.gdeiassistant.core.admin.service.AdminReportService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 面向普通登录用户的社区内容举报入口。响应不带举报记录，避免把被举报用户的账号返回给举报人。
 */
@RestController
@Validated
public class ModerationReportController {

    private final AdminReportService adminReportService;

    public ModerationReportController(AdminReportService adminReportService) {
        this.adminReportService = adminReportService;
    }

    public record ReportRequest(
            @NotBlank @Size(max = 32) String module,
            @NotBlank @Size(max = 64) String targetId,
            @NotBlank @Size(max = 64) String reason,
            @Size(max = 300) String detail
    ) {}

    @RateLimit(maxRequests = 5, windowSeconds = 60)
    @PostMapping("/api/moderation/report")
    public JsonResult submitReport(
            HttpServletRequest request,
            @RequestBody @Validated ReportRequest body) throws DataNotExistException {
        Object userAttr = request.getAttribute("user");
        if (!(userAttr instanceof User user) || user.getUsername() == null || user.getUsername().isBlank()) {
            return new JsonResult(false, Messages.forLanguage("request.invalid", request.getHeader("Accept-Language")));
        }
        adminReportService.submitReport(
                user.getUsername(), body.module(), body.targetId(), body.reason(), body.detail()
        );
        return new JsonResult(true);
    }
}
