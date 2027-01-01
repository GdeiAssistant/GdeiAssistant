package cn.gdeiassistant.core.campuscredential.service;

import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.core.campuscredential.mapper.CampusCredentialConsentMapper;
import cn.gdeiassistant.core.campuscredential.pojo.dto.CampusCredentialConsentDTO;
import cn.gdeiassistant.core.campuscredential.pojo.entity.CampusCredentialConsentEntity;
import cn.gdeiassistant.core.campuscredential.pojo.vo.CampusCredentialStatusVO;
import cn.gdeiassistant.core.privacy.mapper.PrivacyMapper;
import cn.gdeiassistant.core.privacy.pojo.entity.PrivacyEntity;
import cn.gdeiassistant.core.user.mapper.UserMapper;
import cn.gdeiassistant.core.user.pojo.entity.CampusAccountView;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.sql.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CampusCredentialServiceTest {

    private static final String USERNAME = "campususer2026";
    private static final String SESSION_ID = "session-1";

    @Mock
    private CampusCredentialConsentMapper campusCredentialConsentMapper;

    @Mock
    private PrivacyMapper privacyMapper;

    @Mock
    private UserMapper userMapper;

    @Mock
    private UserCertificateService userCertificateService;

    @InjectMocks
    private CampusCredentialService campusCredentialService;

    @Test
    void recordConsentCreatesActiveConsentAndEnablesQuickAuth() throws Exception {
        PrivacyEntity privacy = new PrivacyEntity();
        privacy.setUsername(USERNAME);
        privacy.setQuickAuthAllow(true);

        CampusAccountView userEntity = new CampusAccountView();
        userEntity.setUsername(USERNAME);
        userEntity.setPassword("saved-password");

        CampusCredentialConsentEntity activeConsent = consent("LOGIN", null);

        when(privacyMapper.selectPrivacy(USERNAME)).thenReturn(privacy, privacy);
        when(campusCredentialConsentMapper.selectLatestActiveConsent(USERNAME, CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL))
                .thenReturn(null, activeConsent);
        when(campusCredentialConsentMapper.selectLatestConsent(USERNAME, CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL))
                .thenReturn(activeConsent);
        when(userMapper.selectUser(USERNAME)).thenReturn(userEntity);

        CampusCredentialConsentDTO dto = new CampusCredentialConsentDTO();
        dto.setScene("LOGIN");
        dto.setPolicyDate("2026-04-25");
        dto.setEffectiveDate("2026-05-11");

        CampusCredentialStatusVO status = campusCredentialService.recordConsentByUsername(USERNAME, dto);

        verify(campusCredentialConsentMapper).insertConsent(any(CampusCredentialConsentEntity.class));
        verify(privacyMapper).updateQuickAuth(true, USERNAME);
        assertTrue(Boolean.TRUE.equals(status.getHasActiveConsent()));
        assertTrue(Boolean.TRUE.equals(status.getHasSavedCredential()));
        assertTrue(Boolean.TRUE.equals(status.getQuickAuthEnabled()));
        assertNotNull(status.getMaskedCampusAccount());
        assertFalse(status.getMaskedCampusAccount().contains(USERNAME));
    }

    @Test
    void statusWithoutConsentTreatsQuickAuthAsDisabled() {
        PrivacyEntity privacy = new PrivacyEntity();
        privacy.setUsername(USERNAME);
        privacy.setQuickAuthAllow(true);

        CampusAccountView userEntity = new CampusAccountView();
        userEntity.setUsername(USERNAME);
        userEntity.setPassword("legacy-saved-password");

        when(privacyMapper.selectPrivacy(USERNAME)).thenReturn(privacy);
        when(userMapper.selectUser(USERNAME)).thenReturn(userEntity);
        when(campusCredentialConsentMapper.selectLatestConsent(USERNAME, CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL))
                .thenReturn(null);
        when(campusCredentialConsentMapper.selectLatestActiveConsent(USERNAME, CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL))
                .thenReturn(null);

        CampusCredentialStatusVO status = campusCredentialService.getStatusByUsername(USERNAME);

        assertFalse(Boolean.TRUE.equals(status.getHasActiveConsent()));
        assertTrue(Boolean.TRUE.equals(status.getHasSavedCredential()));
        assertFalse(Boolean.TRUE.equals(status.getQuickAuthEnabled()));
    }

    @Test
    void recordConsentDoesNotReEnableQuickAuthWhenActiveConsentAlreadyExists() throws Exception {
        PrivacyEntity privacy = new PrivacyEntity();
        privacy.setUsername(USERNAME);
        privacy.setQuickAuthAllow(false);

        CampusAccountView userEntity = new CampusAccountView();
        userEntity.setUsername(USERNAME);
        userEntity.setPassword("saved-password");

        CampusCredentialConsentEntity activeConsent = consent("LOGIN", null);

        when(privacyMapper.selectPrivacy(USERNAME)).thenReturn(privacy);
        when(campusCredentialConsentMapper.selectLatestActiveConsent(USERNAME, CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL))
                .thenReturn(activeConsent);
        when(campusCredentialConsentMapper.selectLatestConsent(USERNAME, CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL))
                .thenReturn(activeConsent);
        when(userMapper.selectUser(USERNAME)).thenReturn(userEntity);

        CampusCredentialStatusVO status = campusCredentialService.recordConsentByUsername(USERNAME, new CampusCredentialConsentDTO());

        verify(campusCredentialConsentMapper, never()).insertConsent(any(CampusCredentialConsentEntity.class));
        verify(privacyMapper, never()).updateQuickAuth(true, USERNAME);
        assertTrue(Boolean.TRUE.equals(status.getHasActiveConsent()));
        assertFalse(Boolean.TRUE.equals(status.getQuickAuthEnabled()));
    }

    @Test
    void recordConsentUsesServerManagedPolicyMetadata() throws Exception {
        PrivacyEntity privacy = new PrivacyEntity();
        privacy.setUsername(USERNAME);
        privacy.setQuickAuthAllow(true);

        CampusAccountView userEntity = new CampusAccountView();
        userEntity.setUsername(USERNAME);
        userEntity.setPassword("saved-password");

        CampusCredentialConsentEntity activeConsent = consent("LOGIN", null);

        when(privacyMapper.selectPrivacy(USERNAME)).thenReturn(privacy, privacy);
        when(campusCredentialConsentMapper.selectLatestActiveConsent(USERNAME, CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL))
                .thenReturn(null, activeConsent);
        when(campusCredentialConsentMapper.selectLatestConsent(USERNAME, CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL))
                .thenReturn(activeConsent);
        when(userMapper.selectUser(USERNAME)).thenReturn(userEntity);

        CampusCredentialConsentDTO dto = new CampusCredentialConsentDTO();
        dto.setScene("LOGIN");
        dto.setPolicyDate("2000-01-01");
        dto.setEffectiveDate("2000-01-02");

        campusCredentialService.recordConsentByUsername(USERNAME, dto);

        ArgumentCaptor<CampusCredentialConsentEntity> captor = ArgumentCaptor.forClass(CampusCredentialConsentEntity.class);
        verify(campusCredentialConsentMapper).insertConsent(captor.capture());
        assertEquals(Date.valueOf(CampusCredentialService.DEFAULT_POLICY_DATE), captor.getValue().getPolicyDate());
        assertEquals(Date.valueOf(CampusCredentialService.DEFAULT_EFFECTIVE_DATE), captor.getValue().getEffectiveDate());
    }

    @Test
    void consentAfterAPolicyChangeIsRecordedOnceWithoutTouchingQuickAuth() throws Exception {
        CampusCredentialConsentEntity earlier = consent(CampusCredentialService.SCENE_LOGIN, null);
        earlier.setPolicyDate(Date.valueOf("2026-04-25"));
        when(campusCredentialConsentMapper.selectLatestActiveConsent(USERNAME, CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL))
                .thenReturn(earlier, consent(CampusCredentialService.SCENE_LOGIN, null));

        campusCredentialService.recordConsentByUsername(USERNAME, new CampusCredentialConsentDTO());
        campusCredentialService.recordConsentByUsername(USERNAME, new CampusCredentialConsentDTO());

        verify(campusCredentialConsentMapper, times(1)).insertConsent(any(CampusCredentialConsentEntity.class));
        verify(privacyMapper, never()).updateQuickAuth(anyBoolean(), anyString());
    }

    @Test
    void revokeConsentDisablesQuickAuthAndClearsSavedCredentialState() throws Exception {
        User user = new User(USERNAME, "runtime-password");
        PrivacyEntity privacy = new PrivacyEntity();
        privacy.setUsername(USERNAME);
        privacy.setQuickAuthAllow(false);

        CampusAccountView userEntity = new CampusAccountView();
        userEntity.setUsername(USERNAME);
        userEntity.setPassword(null);

        CampusCredentialConsentEntity revokedConsent = consent("SETTINGS", new java.util.Date());

        when(userCertificateService.getUserLoginCertificate(SESSION_ID)).thenReturn(user);
        when(privacyMapper.selectPrivacy(USERNAME)).thenReturn(privacy);
        when(userMapper.selectUser(USERNAME)).thenReturn(userEntity);
        when(campusCredentialConsentMapper.selectLatestConsent(USERNAME, CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL))
                .thenReturn(revokedConsent);
        when(campusCredentialConsentMapper.selectLatestActiveConsent(USERNAME, CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL))
                .thenReturn(null);

        CampusCredentialStatusVO status = campusCredentialService.revokeConsent(SESSION_ID);

        verify(campusCredentialConsentMapper).revokeActiveConsents(eq(USERNAME), eq(CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL), any(java.util.Date.class), eq("USER_REVOKED"));
        verify(privacyMapper).updateQuickAuth(false, USERNAME);
        verify(userMapper).clearPassword(USERNAME);
        verify(userCertificateService).clearReusableCredentials(USERNAME);
        verify(userCertificateService).clearUserLoginAndSession(SESSION_ID);
        assertFalse(Boolean.TRUE.equals(status.getHasActiveConsent()));
        assertFalse(Boolean.TRUE.equals(status.getHasSavedCredential()));
        assertFalse(Boolean.TRUE.equals(status.getQuickAuthEnabled()));
    }

    @Test
    void deleteSavedCredentialIsIdempotentWithoutActiveConsent() throws Exception {
        User user = new User(USERNAME, "runtime-password");
        PrivacyEntity privacy = new PrivacyEntity();
        privacy.setUsername(USERNAME);
        privacy.setQuickAuthAllow(false);

        CampusAccountView userEntity = new CampusAccountView();
        userEntity.setUsername(USERNAME);
        userEntity.setPassword(null);

        when(userCertificateService.getUserLoginCertificate(SESSION_ID)).thenReturn(user);
        when(privacyMapper.selectPrivacy(USERNAME)).thenReturn(privacy);
        when(userMapper.selectUser(USERNAME)).thenReturn(userEntity);
        when(campusCredentialConsentMapper.selectLatestConsent(USERNAME, CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL))
                .thenReturn(null);
        when(campusCredentialConsentMapper.selectLatestActiveConsent(USERNAME, CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL))
                .thenReturn(null);

        CampusCredentialStatusVO status = campusCredentialService.deleteSavedCredential(SESSION_ID);

        verify(campusCredentialConsentMapper).revokeActiveConsents(eq(USERNAME), eq(CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL), any(java.util.Date.class), eq("CREDENTIAL_DELETED"));
        verify(userMapper).clearPassword(USERNAME);
        verify(userCertificateService).clearReusableCredentials(USERNAME);
        verify(userCertificateService).clearUserLoginAndSession(SESSION_ID);
        assertFalse(Boolean.TRUE.equals(status.getHasSavedCredential()));
        assertFalse(Boolean.TRUE.equals(status.getQuickAuthEnabled()));
    }

    @Test
    void enablingQuickAuthFailsWithoutActiveConsent() {
        User user = new User(USERNAME, "runtime-password");
        when(userCertificateService.getUserLoginCertificate(SESSION_ID)).thenReturn(user);
        when(campusCredentialConsentMapper.selectLatestActiveConsent(USERNAME, CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL))
                .thenReturn(null);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> campusCredentialService.updateQuickAuth(SESSION_ID, true));
        assertTrue(exception.getMessage().contains("授权"));
        verify(privacyMapper, never()).updateQuickAuth(true, USERNAME);
    }

    @Test
    void enablingQuickAuthFailsWithoutSavedCredential() {
        User user = new User(USERNAME, "runtime-password");
        PrivacyEntity privacy = new PrivacyEntity();
        privacy.setUsername(USERNAME);
        privacy.setQuickAuthAllow(false);

        CampusAccountView userEntity = new CampusAccountView();
        userEntity.setUsername(USERNAME);
        userEntity.setPassword(null);

        CampusCredentialConsentEntity activeConsent = consent("LOGIN", null);

        when(userCertificateService.getUserLoginCertificate(SESSION_ID)).thenReturn(user);
        when(privacyMapper.selectPrivacy(USERNAME)).thenReturn(privacy);
        when(userMapper.selectUser(USERNAME)).thenReturn(userEntity);
        when(campusCredentialConsentMapper.selectLatestActiveConsent(USERNAME, CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL))
                .thenReturn(activeConsent);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> campusCredentialService.updateQuickAuth(SESSION_ID, true));
        assertTrue(exception.getMessage().contains("校园凭证"));
        verify(privacyMapper, never()).updateQuickAuth(true, USERNAME);
    }

    @Test
    void filterUsersWithEffectiveQuickAuthExcludesRevokedAndDisabledUsers() {
        User enabledUser = new User("enabled-user");
        User noConsentUser = new User("no-consent-user");
        User disabledUser = new User("disabled-user");

        when(campusCredentialConsentMapper.selectUsernamesWithEffectiveQuickAuth(
                List.of("enabled-user", "no-consent-user", "disabled-user"),
                CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL
        )).thenReturn(List.of("enabled-user"));

        List<User> filtered = campusCredentialService.filterUsersWithEffectiveQuickAuth(
                List.of(enabledUser, noConsentUser, disabledUser)
        );

        assertEquals(1, filtered.size());
        assertEquals("enabled-user", filtered.get(0).getUsername());
        verify(campusCredentialConsentMapper, times(1)).selectUsernamesWithEffectiveQuickAuth(
                List.of("enabled-user", "no-consent-user", "disabled-user"),
                CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL
        );
        verifyNoInteractions(privacyMapper, userMapper);
        verify(campusCredentialConsentMapper, never()).selectLatestConsent(anyString(), anyString());
        verify(campusCredentialConsentMapper, never()).selectLatestActiveConsent(anyString(), anyString());
    }

    @Test
    void filterUsersWithEffectiveQuickAuthDeduplicatesSkipsBlankAndHandlesEmptyBatch() {
        User first = new User("enabled-user");
        User duplicate = new User("enabled-user");
        User blank = new User(" ");

        when(campusCredentialConsentMapper.selectUsernamesWithEffectiveQuickAuth(
                List.of("enabled-user"),
                CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL
        )).thenReturn(List.of("enabled-user"));

        List<User> filtered = campusCredentialService.filterUsersWithEffectiveQuickAuth(
                java.util.Arrays.asList(null, blank, first, duplicate)
        );

        assertEquals(1, filtered.size());
        assertSame(first, filtered.get(0));
        verify(campusCredentialConsentMapper, times(1)).selectUsernamesWithEffectiveQuickAuth(
                List.of("enabled-user"),
                CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL
        );

        assertTrue(campusCredentialService.filterUsersWithEffectiveQuickAuth(
                java.util.Arrays.asList(null, new User(""), new User("  "))
        ).isEmpty());
        verifyNoMoreInteractions(campusCredentialConsentMapper);
    }

    private CampusCredentialConsentEntity consent(String scene, java.util.Date revokedAt) {
        CampusCredentialConsentEntity entity = new CampusCredentialConsentEntity();
        entity.setUsername(USERNAME);
        entity.setConsentType(CampusCredentialService.CONSENT_TYPE_CAMPUS_CREDENTIAL);
        entity.setPolicyDate(Date.valueOf(CampusCredentialService.DEFAULT_POLICY_DATE));
        entity.setEffectiveDate(Date.valueOf(CampusCredentialService.DEFAULT_EFFECTIVE_DATE));
        entity.setScene(scene);
        entity.setConsentedAt(new java.util.Date());
        entity.setRevokedAt(revokedAt);
        return entity;
    }
}
