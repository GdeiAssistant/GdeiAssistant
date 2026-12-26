package cn.gdeiassistant.core.userlogin.controller;

import cn.gdeiassistant.common.annotation.RateLimit;
import cn.gdeiassistant.common.constant.ErrorConstantUtils;
import cn.gdeiassistant.common.i18n.Messages;
import cn.gdeiassistant.common.pojo.result.DataJsonResult;
import cn.gdeiassistant.core.userlogin.service.SchoolDiscoveryService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

@RestController
public class SchoolSubmissionController implements RateLimit.IpScope {
    public record Submission(@NotBlank @Size(max = 512) String url) {
        @Override public String toString() { return "Submission[redacted]"; }
    }

    private final Optional<SchoolDiscoveryService> discovery;

    public SchoolSubmissionController(Optional<SchoolDiscoveryService> discovery) {
        this.discovery = discovery;
    }

    @Override public boolean rateLimitEnabled() { return discovery.isPresent(); }

    /** Check whether school suggestions are open */
    @GetMapping("/api/school-submissions")
    public DataJsonResult<Boolean> open() {
        return new DataJsonResult<>(true, discovery.isPresent());
    }

    /** Suggest an academic system URL */
    @PostMapping("/api/school-submissions")
    @RateLimit(maxRequests = 3, windowSeconds = 86400)
    public ResponseEntity<DataJsonResult<String>> submit(@RequestBody Submission body, HttpServletRequest request) {
        if (discovery.isEmpty()) return unsupported(request);
        return switch (discovery.get().submit(body.url())) {
            case ACCEPTED -> reply(request, 200, "ACCEPTED", null, "userlogin.schoolAccepted");
            case ALREADY_AVAILABLE -> reply(request, 200, "ALREADY_AVAILABLE", null, "userlogin.schoolAvailable");
            case LIMITED -> reply(request, 429, null, null, "request.tooFrequent");
            case UNSUPPORTED -> unsupported(request);
        };
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<DataJsonResult<String>> unsupported(HttpServletRequest request) {
        if (discovery.isEmpty()) return reply(request, 200, null, ErrorConstantUtils.FEATURE_NOT_ENABLED, "feature.disabled");
        return reply(request, 400, null, ErrorConstantUtils.SCHOOL_URL_UNSUPPORTED, "userlogin.schoolUrlUnsupported");
    }

    private ResponseEntity<DataJsonResult<String>> reply(HttpServletRequest request, int code, String data,
                                                          String error, String key) {
        var result = new DataJsonResult<>(data != null, data);
        result.setCode(code);
        result.setErrorCode(error);
        result.setMessage(Messages.forLanguage(key, request.getHeader("Accept-Language")));
        var response = ResponseEntity.status(code);
        if (code == 429) response.header("Retry-After", "86400");
        return response.body(result);
    }
}
