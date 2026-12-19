package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.exception.commonexception.FeatureNotEnabledException;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.redis.usercertificate.UserCertificateDao;
import cn.gdeiassistant.integration.httpclient.HttpClientUtils;
import cn.gdeiassistant.common.pojo.entity.UserCertificateEntity;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class UserCertificateServiceTest {

    @Test
    void foreignPrincipalsNeverContactCasForVerificationOrRefresh() {
        var dao = mock(UserCertificateDao.class);
        var http = mock(HttpClientUtils.class);
        var service = new UserCertificateService(null, http, dao, null, null, null);
        var user = new User("west:Student", "synthetic");
        when(dao.queryUserLoginCertificate("session")).thenReturn(user);
        assertThrows(FeatureNotEnabledException.class,
                () -> service.verifyCurrentPassword(user.getUsername(), user.getPassword()));
        assertThrows(FeatureNotEnabledException.class, () -> service.getUserSessionCertificate("session"));
        assertThrows(FeatureNotEnabledException.class,
                () -> service.syncUpdateSessionCertificate("session", user.getUsername(), user.getPassword()));
        assertThrows(FeatureNotEnabledException.class, () -> service.asyncUpdateSessionCertificate("session", user));
        verifyNoInteractions(http);
    }

    @Test
    void sessionRefreshLooksUpCertificateBySessionId() throws Exception {
        UserCertificateDao dao = mock(UserCertificateDao.class);
        when(dao.queryUserSessionCertificate("session-1"))
                .thenReturn(new UserCertificateEntity());

        UserCertificateService service = new UserCertificateService(null, null, dao, null, null, null);

        service.syncUpdateSessionCertificate("session-1", "username", "password");

        verify(dao).queryUserSessionCertificate("session-1");
        verifyNoMoreInteractions(dao);
    }
}
