package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.spi.campus.SchoolId;
import cn.gdeiassistant.core.demo.DemoAccount;
import cn.gdeiassistant.core.userdata.service.UserDataService;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;

public final class LoginFixture {

    private LoginFixture() { }

    public static UserLoginService service(UserCertificateService certificates, UserDataService data) {
        return service(certificates, data, new DemoAccount(new MockEnvironment(), false, "", ""));
    }

    public static UserLoginService service(UserCertificateService certificates, UserDataService data, DemoAccount demo) {
        var catalog = new SchoolCatalog(new CampusProperties(SchoolId.GDEI, null), demo,
                List.of(new GdeiCasAuthProvider(certificates, data), new DemoAuthProvider(demo, certificates, data)));
        return new UserLoginService(catalog, demo);
    }
}
