package cn.gdeiassistant.core.userlogin.controller;

import cn.gdeiassistant.common.annotation.RateLimit;
import cn.gdeiassistant.common.constant.ErrorConstantUtils;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.AccountCleanupPendingException;
import cn.gdeiassistant.common.pojo.result.DataJsonResult;
import cn.gdeiassistant.common.pojo.result.JsonResult;
import cn.gdeiassistant.common.tools.utils.JwtUtil;
import cn.gdeiassistant.common.tools.utils.AnonymizeUtils;
import cn.gdeiassistant.core.campuscredential.pojo.dto.CampusCredentialConsentDTO;
import cn.gdeiassistant.core.campuscredential.service.CampusCredentialService;
import cn.gdeiassistant.common.i18n.MessageCatalog;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.core.user.pojo.dto.UserLoginDTO;
import cn.gdeiassistant.core.userdata.service.UserDataService;
import cn.gdeiassistant.core.userlogin.service.LoginThrottle;
import cn.gdeiassistant.core.userlogin.service.SchoolCatalog.SchoolNotAvailableException;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.core.userlogin.service.UserLoginService;
import cn.gdeiassistant.core.userlogin.service.UserLoginService.ResolvedLogin;
import cn.gdeiassistant.integration.httpclient.HttpClientUtils;
import cn.gdeiassistant.common.validgroup.user.UserLoginValidGroup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import cn.gdeiassistant.common.i18n.Messages;

/**
 * 前后端分离 JWT 鉴权：登录/登出接口，不依赖 HttpSession，返回 JWT Token。
 * 路径为 /api/auth（登录 POST /api/auth/login、登出 POST /api/auth/logout），
 * 已在 ApiAuthInterceptor 白名单 /api/auth 下放行，无 Filter 对本 Controller 做重定向。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final HttpClientUtils httpClientUtils;

    private static final Logger logger = LoggerFactory.getLogger(AuthController.class);

    private final UserLoginService userLoginService;

    private final UserCertificateService userCertificateService;

    private final JwtUtil jwtUtil;

    private final CampusCredentialService campusCredentialService;

    private final UserDataService userDataService;

    private final LoginThrottle loginThrottle;

    public AuthController(HttpClientUtils httpClientUtils, UserLoginService userLoginService,
                          UserCertificateService userCertificateService, JwtUtil jwtUtil,
                          CampusCredentialService campusCredentialService, UserDataService userDataService,
                          LoginThrottle loginThrottle) {
        this.loginThrottle = loginThrottle;
        this.httpClientUtils = httpClientUtils;
        this.userLoginService = userLoginService;
        this.userCertificateService = userCertificateService;
        this.jwtUtil = jwtUtil;
        this.campusCredentialService = campusCredentialService;
        this.userDataService = userDataService;
    }

    /**
     * 用户登录（JWT）
     * 账号密码校验通过后签发 JWT，载荷包含应用内身份 username 和实际登录学校 school。
     * 返回格式：{ "code": 200, "message": "success", "data": { "token": "eyJhb..." } }
     */
    @PostMapping("/login")
    @RateLimit(maxRequests = 5, windowSeconds = 60)
    public DataJsonResult<Map<String, String>> login(
            @Validated(UserLoginValidGroup.class) @RequestBody UserLoginDTO dto,
            HttpServletRequest request,
            HttpServletResponse response) {
        String language = request != null ? request.getHeader("Accept-Language") : null;
        ResolvedLogin login;
        try {
            login = userLoginService.resolveClientLogin(dto.getSchoolId(), dto.getUsername());
        } catch (TransientDataAccessResourceException unavailable) {
            response.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
            return new DataJsonResult<>(JsonResult.serviceUnavailable(language));
        } catch (SchoolNotAvailableException e) {
            return unavailableSchool(response, language);
        } catch (PasswordIncorrectException e) {
            return incorrectCredentials(response, language, e);
        }
        String principal = login.principal();
        long retry = loginThrottle.retryAfterSeconds(principal);
        if (retry > 0) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", Long.toString(retry));
            DataJsonResult<Map<String, String>> err = new DataJsonResult<>(false, null);
            err.setCode(HttpStatus.TOO_MANY_REQUESTS.value());
            err.setErrorCode(ErrorConstantUtils.LOGIN_THROTTLED);
            err.setMessage(Messages.forLanguage("userlogin.loginThrottled", language));
            return err;
        }
        String password = dto.getPassword();
        String sessionId = UUID.randomUUID().toString().replace("-", "");
        boolean persistCredential = Boolean.TRUE.equals(dto.getCampusCredentialConsent());
        boolean consentPersisted = !persistCredential;
        try {
            userLoginService.userLogin(sessionId, login, password, false);
        } catch (SchoolNotAvailableException e) {
            return unavailableSchool(response, language);
        } catch (AccountCleanupPendingException e) {
            response.setStatus(HttpStatus.CONFLICT.value());
            DataJsonResult<Map<String, String>> err = new DataJsonResult<>(false, null);
            err.setCode(ErrorConstantUtils.ACCOUNT_CLEANUP_PENDING);
            err.setMessage(MessageCatalog.localizeMessage(e.getMessage(), language));
            return err;
        } catch (PasswordIncorrectException e) {
            loginThrottle.passwordRejected(principal);
            return incorrectCredentials(response, language, e);
        } catch (Exception e) {
            logger.error("登录过程发生异常", e);
            response.setStatus(HttpStatus.INTERNAL_SERVER_ERROR.value());
            DataJsonResult<Map<String, String>> err = new DataJsonResult<>(false, null);
            err.setCode(ErrorConstantUtils.INTERNAL_SERVER_ERROR);
            err.setMessage(Messages.forLanguage("system.busy.loginFailed", language));
            return err;
        }
        loginThrottle.loginSucceeded(principal);
        if (persistCredential) {
            try {
                CampusCredentialConsentDTO consentDTO = new CampusCredentialConsentDTO();
                consentDTO.setScene(CampusCredentialService.SCENE_LOGIN);
                consentDTO.setPolicyDate(CampusCredentialService.DEFAULT_POLICY_DATE);
                consentDTO.setEffectiveDate(CampusCredentialService.DEFAULT_EFFECTIVE_DATE);
                campusCredentialService.recordConsentByUsername(principal, consentDTO);
                userDataService.syncUserData(new User(principal, password), true);
                consentPersisted = true;
            } catch (Exception e) {
                String maskedUsername = String.valueOf(AnonymizeUtils.maskUsername(principal))
                        .replace('\n', '_')
                        .replace('\r', '_');
                logger.warn("登录成功后记录校园凭证授权失败，username={}", maskedUsername, e);
            }
        }
        String jwt = jwtUtil.createToken(sessionId, principal, login.effectiveSchool());
        Map<String, String> data = new HashMap<>();
        data.put("token", jwt);
        if (persistCredential) {
            data.put("campusCredentialConsentPersisted", String.valueOf(consentPersisted));
        }
        DataJsonResult<Map<String, String>> result = new DataJsonResult<>(true, data);
        result.setCode(200);
        result.setMessage("success");
        return result;
    }

    private DataJsonResult<Map<String, String>> unavailableSchool(HttpServletResponse response, String language) {
        response.setStatus(HttpStatus.BAD_REQUEST.value());
        DataJsonResult<Map<String, String>> err = new DataJsonResult<>(false, null);
        err.setCode(HttpStatus.BAD_REQUEST.value());
        err.setErrorCode(ErrorConstantUtils.SCHOOL_NOT_AVAILABLE);
        err.setMessage(Messages.forLanguage("userlogin.schoolNotAvailable", language));
        return err;
    }

    private DataJsonResult<Map<String, String>> incorrectCredentials(HttpServletResponse response, String language,
                                                                     PasswordIncorrectException e) {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        DataJsonResult<Map<String, String>> err = new DataJsonResult<>(false, null);
        err.setCode(ErrorConstantUtils.PASSWORD_INCORRECT);
        err.setMessage(MessageCatalog.localizeMessage(
                e.getMessage() != null ? e.getMessage() : "账号或密码错误", language));
        return err;
    }

    /**
     * 轻量 session/token 校验端点。
     * JWT 签名和 Redis session 有效性由 JwtSessionIdFilter + ApiAuthInterceptor 保证——
     * 请求到达此方法时 token 必然有效。不查询用户资料，返回标准成功响应。
     * 返回格式：{ "code": 200, "message": "success", "success": true, "data": null }
     */
    @GetMapping("/validate")
    public DataJsonResult<Void> validate() {
        DataJsonResult<Void> result = new DataJsonResult<>(true, null);
        result.setCode(200);
        result.setMessage("success");
        return result;
    }

    /**
     * 退出登录：根据当前请求的 sessionId（由 JwtSessionIdFilter 注入）清理 Redis 中的登录/会话凭证，使该 JWT 事实失效。
     * 返回标准 JSON：{ "code": 200, "message": "success", "data": null }。
     */
    @PostMapping("/logout")
    public DataJsonResult<Void> logout(HttpServletRequest request) {
        String sessionId = (String) request.getAttribute("sessionId");
        if (sessionId != null && !sessionId.isEmpty()) {
            httpClientUtils.clearHttpClientCookieStore(sessionId);
            userCertificateService.clearUserLoginAndSession(sessionId);
        }
        DataJsonResult<Void> result = new DataJsonResult<>(true, null);
        result.setCode(200);
        result.setMessage("success");
        return result;
    }
}
