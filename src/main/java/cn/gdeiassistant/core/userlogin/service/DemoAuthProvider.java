package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.i18n.Messages;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.spi.campus.AuthProvider;
import cn.gdeiassistant.common.spi.campus.SchoolId;
import cn.gdeiassistant.core.demo.DemoAccount;
import cn.gdeiassistant.core.userdata.service.UserDataService;
import org.springframework.stereotype.Component;

@Component
public class DemoAuthProvider implements AuthProvider {

    private final DemoAccount demoAccount;
    private final UserCertificateService userCertificateService;
    private final UserDataService userDataService;

    public DemoAuthProvider(DemoAccount demoAccount, UserCertificateService userCertificateService,
                            UserDataService userDataService) {
        this.demoAccount = demoAccount;
        this.userCertificateService = userCertificateService;
        this.userDataService = userDataService;
    }

    @Override
    public String authType() { return "demo"; }

    @Override
    public boolean supports(String schoolId) { return SchoolId.DEMO.equals(schoolId); }

    @Override
    public String authenticate(String sessionId, String principal, String rawUsername,
                               String password, boolean persistCredential) throws Exception {
        if (!demoAccount.passwordMatches(rawUsername, password)) {
            throw new PasswordIncorrectException(Messages.get("userlogin.loginCredentialsIncorrect"));
        }
        userDataService.syncUserData(new User(principal, password), persistCredential);
        userCertificateService.saveUserLoginCertificate(sessionId, principal, password);
        return rawUsername;
    }
}
