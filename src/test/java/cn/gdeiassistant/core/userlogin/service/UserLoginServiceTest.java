package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.core.demo.DemoAccount;
import cn.gdeiassistant.core.userdata.service.UserDataService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class UserLoginServiceTest {

    @Mock
    private UserCertificateService userCertificateService;

    @Mock
    private UserDataService userDataService;

    private UserLoginService userLoginService;

    @BeforeEach
    void setUp() {
        userLoginService = LoginFixture.service(userCertificateService, userDataService);
    }

    @Test
    void loginAlwaysUsesRemoteSchoolFlowForCampusCredentialLogin() throws Exception {
        userLoginService.userLogin("session-1", userLoginService.resolveClientLogin(null, "campus-user"), "raw-password", false);

        verify(userCertificateService).syncUpdateSessionCertificate("session-1", "campus-user", "raw-password");
        verify(userCertificateService).saveUserLoginCertificate("session-1", "campus-user", "raw-password");
        verify(userDataService).syncUserData(any(), eq(false));
    }

    @Test
    void loginPropagatesPersistCredentialFlagToUserDataSync() throws Exception {
        userLoginService.userLogin("session-1", userLoginService.resolveClientLogin(null, "campus-user"), "raw-password", true);

        verify(userCertificateService).syncUpdateSessionCertificate("session-1", "campus-user", "raw-password");
        verify(userCertificateService).saveUserLoginCertificate("session-1", "campus-user", "raw-password");
        verify(userDataService).syncUserData(any(), eq(true));
    }

    @Test
    void stagingDemoAccountSkipsRemoteCasWhenEnabledAndCredentialsMatch() throws Exception {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("staging");
        UserLoginService service = LoginFixture.service(userCertificateService, userDataService,
                new DemoAccount(env, true, "demo-student", "demo-token-value"));

        service.userLogin("session-demo", service.resolveClientLogin(null, "demo-student"), "demo-token-value", false);

        verify(userCertificateService, never()).syncUpdateSessionCertificate(anyString(), anyString(), anyString());
        verify(userDataService).syncUserData(any(), eq(false));
        verify(userCertificateService).saveUserLoginCertificate("session-demo", "demo-student", "demo-token-value");
    }

    @Test
    void stagingDemoAccountRejectsWrongPasswordWithoutCallingRemoteCas() throws Exception {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("staging");
        UserLoginService service = LoginFixture.service(userCertificateService, userDataService,
                new DemoAccount(env, true, "demo-student", "demo-token-value"));

        assertThrows(PasswordIncorrectException.class,
                () -> service.userLogin("session-demo", service.resolveClientLogin(null, "demo-student"), "wrong-value", false));

        verify(userCertificateService, never()).syncUpdateSessionCertificate(anyString(), anyString(), anyString());
        verify(userDataService, never()).syncUserData(any(), eq(false));
    }

    @Test
    void productionProfileForcesRemoteCasEvenIfDemoConfigIsEnabled() throws Exception {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("production");
        UserLoginService service = LoginFixture.service(userCertificateService, userDataService,
                new DemoAccount(env, true, "demo-student", "demo-token-value"));

        service.userLogin("session-prod", service.resolveClientLogin(null, "demo-student"), "demo-token-value", false);

        verify(userCertificateService).syncUpdateSessionCertificate("session-prod", "demo-student", "demo-token-value");
        verify(userDataService).syncUserData(any(), eq(false));
        verify(userCertificateService).saveUserLoginCertificate("session-prod", "demo-student", "demo-token-value");
    }

    @Test
    void stagingDemoAdminAccountAuthenticatesSeparatelyFromDemoStudent() throws Exception {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("staging");
        DemoAccount demo = new DemoAccount(env, true, "demo-student", "student-pass", "demo-admin", "admin-pass");
        UserLoginService service = LoginFixture.service(userCertificateService, userDataService, demo);

        service.userLogin("session-admin", service.resolveClientLogin(null, "demo-admin"), "admin-pass", false);
        verify(userCertificateService, never()).syncUpdateSessionCertificate(anyString(), anyString(), anyString());
        verify(userCertificateService).saveUserLoginCertificate("session-admin", "demo-admin", "admin-pass");

        // 两个演示账号密码不能混用
        assertThrows(PasswordIncorrectException.class,
                () -> service.userLogin("session-bad", service.resolveClientLogin(null, "demo-admin"), "student-pass", false));
        assertThrows(PasswordIncorrectException.class,
                () -> service.userLogin("session-bad2", service.resolveClientLogin(null, "demo-student"), "admin-pass", false));

        // production profile 下演示管理员账号同样禁用
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("production");
        DemoAccount prodDemo = new DemoAccount(prodEnv, true, "demo-student", "student-pass", "demo-admin", "admin-pass");
        assertFalse(prodDemo.matches("demo-admin"));
        assertFalse(prodDemo.isEnabled());
    }
}
