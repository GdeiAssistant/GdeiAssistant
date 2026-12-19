package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.spi.campus.LegacyCampus;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.spi.campus.AuthProvider;
import cn.gdeiassistant.common.spi.campus.SchoolId;
import cn.gdeiassistant.core.userdata.service.UserDataService;
import org.springframework.stereotype.Component;

@Component
public class GdeiCasAuthProvider implements AuthProvider {

    private final UserCertificateService userCertificateService;
    private final UserDataService userDataService;

    public GdeiCasAuthProvider(UserCertificateService userCertificateService, UserDataService userDataService) {
        this.userCertificateService = userCertificateService;
        this.userDataService = userDataService;
    }

    @Override
    public String authType() { return "gdei-cas"; }

    @Override
    public boolean supports(String schoolId) { return SchoolId.GDEI.equals(schoolId); }

    @Override
    public String authenticate(String sessionId, String principal, String rawUsername,
                               String password, boolean persistCredential) throws Exception {
        LegacyCampus.checkPrincipal(principal);
        userCertificateService.syncUpdateSessionCertificate(sessionId, rawUsername, password);
        userDataService.syncUserData(new User(principal, password), persistCredential);
        userCertificateService.saveUserLoginCertificate(sessionId, principal, password);
        return rawUsername;
    }
}
