package cn.gdeiassistant.core.campuscredential.service;

import org.springframework.beans.factory.annotation.Qualifier;

import cn.gdeiassistant.common.exception.databaseexception.UserNotExistException;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.tools.utils.AnonymizeUtils;
import cn.gdeiassistant.common.tools.utils.StringUtils;
import cn.gdeiassistant.core.campuscredential.mapper.CampusCredentialConsentMapper;
import cn.gdeiassistant.core.campuscredential.pojo.dto.CampusCredentialConsentDTO;
import cn.gdeiassistant.core.campuscredential.pojo.entity.CampusCredentialConsentEntity;
import cn.gdeiassistant.core.campuscredential.pojo.vo.CampusCredentialStatusVO;
import cn.gdeiassistant.core.privacy.mapper.PrivacyMapper;
import cn.gdeiassistant.core.privacy.pojo.entity.PrivacyEntity;
import cn.gdeiassistant.core.user.mapper.UserMapper;
import cn.gdeiassistant.core.user.pojo.entity.CampusAccountView;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.integration.httpclient.HttpClientUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import cn.gdeiassistant.common.i18n.Messages;

@Service
public class CampusCredentialService {

    private final HttpClientUtils httpClientUtils;

    public static final String CONSENT_TYPE_CAMPUS_CREDENTIAL = "CAMPUS_CREDENTIAL";
    public static final String SCENE_LOGIN = "LOGIN";
    public static final String SCENE_BIND = "BIND";
    public static final String SCENE_QUICK_AUTH = "QUICK_AUTH";
    public static final String SCENE_SETTINGS = "SETTINGS";
    public static final String DEFAULT_POLICY_DATE = "2027-01-01";
    public static final String DEFAULT_EFFECTIVE_DATE = "2027-01-01";
    private static final LocalDate DEFAULT_POLICY_LOCAL_DATE = parseConfiguredDate(DEFAULT_POLICY_DATE);
    private static final LocalDate DEFAULT_EFFECTIVE_LOCAL_DATE = parseConfiguredDate(DEFAULT_EFFECTIVE_DATE);

    private static final Logger logger = LoggerFactory.getLogger(CampusCredentialService.class);
    private static final Set<String> SUPPORTED_SCENES = Set.of(
            SCENE_LOGIN, SCENE_BIND, SCENE_QUICK_AUTH, SCENE_SETTINGS
    );

    private final CampusCredentialConsentMapper campusCredentialConsentMapper;

    private final PrivacyMapper privacyMapper;

    private final UserMapper userMapper;

    private final UserCertificateService userCertificateService;

    public CampusCredentialService(HttpClientUtils httpClientUtils, @Qualifier("campusCredentialConsentMapper") CampusCredentialConsentMapper campusCredentialConsentMapper, @Qualifier("privacyMapper") PrivacyMapper privacyMapper, @Qualifier("userMapper") UserMapper userMapper, UserCertificateService userCertificateService) {
        this.httpClientUtils = httpClientUtils;
        this.campusCredentialConsentMapper = campusCredentialConsentMapper;
        this.privacyMapper = privacyMapper;
        this.userMapper = userMapper;
        this.userCertificateService = userCertificateService;
    }

    public CampusCredentialStatusVO getSelfStatus(String sessionId) throws Exception {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        if (user == null || StringUtils.isBlank(user.getUsername())) {
            throw new UserNotExistException(Messages.get("auth.userMissing"));
        }
        return getStatusByUsername(user.getUsername());
    }

    public CampusCredentialStatusVO recordConsent(String sessionId, CampusCredentialConsentDTO body) throws Exception {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        if (user == null || StringUtils.isBlank(user.getUsername())) {
            throw new UserNotExistException(Messages.get("auth.userMissing"));
        }
        return recordConsentByUsername(user.getUsername(), body);
    }

    public CampusCredentialStatusVO recordConsentByUsername(String username, CampusCredentialConsentDTO body) throws Exception {
        ensurePrivacyRow(username);
        String scene = normalizeScene(body != null ? body.getScene() : null, SCENE_SETTINGS);
        java.util.Date policyDate = Date.valueOf(DEFAULT_POLICY_LOCAL_DATE);
        java.util.Date effectiveDate = Date.valueOf(DEFAULT_EFFECTIVE_LOCAL_DATE);
        CampusCredentialConsentEntity activeConsent = campusCredentialConsentMapper
                .selectLatestActiveConsent(username, CONSENT_TYPE_CAMPUS_CREDENTIAL);
        // Consent to an earlier policy is not consent to this one, so it gets its own record.
        if (activeConsent == null || activeConsent.getPolicyDate() == null
                || activeConsent.getPolicyDate().before(policyDate)) {
            CampusCredentialConsentEntity entity = new CampusCredentialConsentEntity();
            entity.setUsername(username);
            entity.setConsentType(CONSENT_TYPE_CAMPUS_CREDENTIAL);
            entity.setPolicyDate(policyDate);
            entity.setEffectiveDate(effectiveDate);
            entity.setScene(scene);
            entity.setConsentedAt(new java.util.Date());
            campusCredentialConsentMapper.insertConsent(entity);
        }
        if (activeConsent == null) {
            privacyMapper.updateQuickAuth(true, username);
        }
        return getStatusByUsername(username);
    }

    public CampusCredentialStatusVO revokeConsent(String sessionId) throws Exception {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        if (user == null || StringUtils.isBlank(user.getUsername())) {
            throw new UserNotExistException(Messages.get("auth.userMissing"));
        }
        String username = user.getUsername();
        revokeActiveConsent(username, "USER_REVOKED");
        privacyMapper.updateQuickAuth(false, username);
        clearSavedCredentialState(username, sessionId);
        CampusCredentialStatusVO status = getStatusByUsername(username);
        logger.info("校园凭证授权已撤回，username={}", AnonymizeUtils.maskUsername(username));
        return status;
    }

    public CampusCredentialStatusVO deleteSavedCredential(String sessionId) throws Exception {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        if (user == null || StringUtils.isBlank(user.getUsername())) {
            throw new UserNotExistException(Messages.get("auth.userMissing"));
        }
        String username = user.getUsername();
        revokeActiveConsent(username, "CREDENTIAL_DELETED");
        privacyMapper.updateQuickAuth(false, username);
        clearSavedCredentialState(username, sessionId);
        CampusCredentialStatusVO status = getStatusByUsername(username);
        logger.info("已删除保存的校园凭证，username={}", AnonymizeUtils.maskUsername(username));
        return status;
    }

    public CampusCredentialStatusVO updateQuickAuth(String sessionId, boolean enabled) throws Exception {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        if (user == null || StringUtils.isBlank(user.getUsername())) {
            throw new UserNotExistException(Messages.get("auth.userMissing"));
        }
        String username = user.getUsername();
        ensurePrivacyRow(username);
        if (enabled) {
            if (!hasActiveConsent(username)) {
                throw new IllegalArgumentException(Messages.get("campuscredential.fastAuthRequiresGrant"));
            }
            if (!hasSavedCredential(username)) {
                throw new IllegalArgumentException(Messages.get("campuscredential.fastAuthNoCredential"));
            }
            privacyMapper.updateQuickAuth(true, username);
        } else {
            privacyMapper.updateQuickAuth(false, username);
        }
        return getStatusByUsername(username);
    }

    public CampusCredentialStatusVO getStatusByUsername(String username) {
        PrivacyEntity privacyEntity = privacyMapper.selectPrivacy(username);
        CampusAccountView userEntity = userMapper.selectUser(username);
        CampusCredentialConsentEntity latestConsent = campusCredentialConsentMapper
                .selectLatestConsent(username, CONSENT_TYPE_CAMPUS_CREDENTIAL);
        CampusCredentialConsentEntity activeConsent = campusCredentialConsentMapper
                .selectLatestActiveConsent(username, CONSENT_TYPE_CAMPUS_CREDENTIAL);
        boolean hasSavedCredential = userEntity != null && StringUtils.isNotBlank(userEntity.getPassword());
        boolean hasActiveConsent = activeConsent != null;
        boolean quickAuthAllowed = privacyEntity != null && Boolean.TRUE.equals(privacyEntity.getQuickAuthAllow());

        CampusCredentialStatusVO status = new CampusCredentialStatusVO();
        status.setHasActiveConsent(hasActiveConsent);
        status.setHasSavedCredential(hasSavedCredential);
        status.setQuickAuthEnabled(hasActiveConsent && hasSavedCredential && quickAuthAllowed);
        status.setMaskedCampusAccount(StringUtils.isNotBlank(username) ? AnonymizeUtils.maskUsername(username) : null);
        status.setPolicyDate(resolvePolicyDate(activeConsent, latestConsent));
        status.setEffectiveDate(resolveEffectiveDate(activeConsent, latestConsent));
        if (activeConsent != null) {
            status.setConsentedAt(activeConsent.getConsentedAt());
            status.setRevokedAt(null);
        } else if (latestConsent != null) {
            status.setConsentedAt(latestConsent.getConsentedAt());
            status.setRevokedAt(latestConsent.getRevokedAt());
        }
        return status;
    }

    public boolean isEffectiveQuickAuthEnabled(String username) {
        if (StringUtils.isBlank(username)) {
            return false;
        }
        CampusCredentialStatusVO status = getStatusByUsername(username);
        return Boolean.TRUE.equals(status.getQuickAuthEnabled());
    }

    public List<User> filterUsersWithEffectiveQuickAuth(List<User> users) {
        if (users == null || users.isEmpty()) {
            return new ArrayList<>();
        }
        List<User> deduplicatedUsers = new ArrayList<>();
        Set<String> seenUsernames = new LinkedHashSet<>();
        for (User user : users) {
            if (user == null || user.getUsername() == null || user.getUsername().isBlank()) {
                continue;
            }
            if (seenUsernames.add(user.getUsername())) {
                deduplicatedUsers.add(user);
            }
        }
        if (seenUsernames.isEmpty()) {
            return new ArrayList<>();
        }
        List<String> enabledList = campusCredentialConsentMapper.selectUsernamesWithEffectiveQuickAuth(
                new ArrayList<>(seenUsernames),
                CONSENT_TYPE_CAMPUS_CREDENTIAL
        );
        if (enabledList == null || enabledList.isEmpty()) {
            return new ArrayList<>();
        }
        Set<String> enabledUsernames = new HashSet<>(enabledList);
        List<User> filtered = new ArrayList<>();
        for (User user : deduplicatedUsers) {
            if (enabledUsernames.contains(user.getUsername())) {
                filtered.add(user);
            }
        }
        return filtered;
    }

    public boolean hasActiveConsent(String username) {
        if (StringUtils.isBlank(username)) {
            return false;
        }
        return campusCredentialConsentMapper.selectLatestActiveConsent(username, CONSENT_TYPE_CAMPUS_CREDENTIAL) != null;
    }

    public boolean hasSavedCredential(String username) {
        if (StringUtils.isBlank(username)) {
            return false;
        }
        CampusAccountView userEntity = userMapper.selectUser(username);
        return userEntity != null && StringUtils.isNotBlank(userEntity.getPassword());
    }

    private void clearSavedCredentialState(String username, String sessionId) {
        userMapper.clearPassword(username);
        userCertificateService.clearReusableCredentials(username);
        if (StringUtils.isNotBlank(sessionId)) {
            try {
                httpClientUtils.clearHttpClientCookieStore(sessionId);
            } catch (Exception e) {
                logger.warn("清理校园凭证关联 CookieStore 失败", e);
            }
            userCertificateService.clearUserLoginAndSession(sessionId);
        }
    }

    private void revokeActiveConsent(String username, String revokedReason) {
        campusCredentialConsentMapper.revokeActiveConsents(
                username,
                CONSENT_TYPE_CAMPUS_CREDENTIAL,
                new java.util.Date(),
                revokedReason
        );
    }

    private void ensurePrivacyRow(String username) {
        PrivacyEntity privacyEntity = privacyMapper.selectPrivacy(username);
        if (privacyEntity == null) {
            privacyMapper.initPrivacy(username);
        }
    }

    private String normalizeScene(String scene, String defaultScene) {
        String normalized = StringUtils.isBlank(scene) ? defaultScene : scene.trim().toUpperCase();
        if (!SUPPORTED_SCENES.contains(normalized)) {
            throw new IllegalArgumentException(Messages.get("campuscredential.grantSceneInvalid"));
        }
        return normalized;
    }

    private static LocalDate parseConfiguredDate(String raw) {
        try {
            return LocalDate.parse(raw);
        } catch (Exception e) {
            throw new IllegalArgumentException(Messages.get("campuscredential.grantDateFormatInvalid"));
        }
    }

    private java.util.Date resolvePolicyDate(CampusCredentialConsentEntity activeConsent,
                                             CampusCredentialConsentEntity latestConsent) {
        if (activeConsent != null && activeConsent.getPolicyDate() != null) {
            return activeConsent.getPolicyDate();
        }
        if (latestConsent != null && latestConsent.getPolicyDate() != null) {
            return latestConsent.getPolicyDate();
        }
        return Date.valueOf(DEFAULT_POLICY_LOCAL_DATE);
    }

    private java.util.Date resolveEffectiveDate(CampusCredentialConsentEntity activeConsent,
                                                CampusCredentialConsentEntity latestConsent) {
        if (activeConsent != null && activeConsent.getEffectiveDate() != null) {
            return activeConsent.getEffectiveDate();
        }
        if (latestConsent != null && latestConsent.getEffectiveDate() != null) {
            return latestConsent.getEffectiveDate();
        }
        return Date.valueOf(DEFAULT_EFFECTIVE_LOCAL_DATE);
    }
}
