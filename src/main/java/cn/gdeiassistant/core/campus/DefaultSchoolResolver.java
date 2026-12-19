package cn.gdeiassistant.core.campus;

import cn.gdeiassistant.common.spi.campus.SchoolId;
import cn.gdeiassistant.common.spi.campus.SchoolPrincipal;
import cn.gdeiassistant.common.spi.campus.SchoolResolver;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class DefaultSchoolResolver implements SchoolResolver {

    private final UserCertificateService certificates;
    private final String defaultSchool;

    public DefaultSchoolResolver(UserCertificateService certificates,
                                 @Value("${campus.default-school:" + SchoolId.GDEI + "}") String defaultSchool) {
        this.certificates = certificates;
        this.defaultSchool = defaultSchool;
    }

    @Override
    public String resolve(String username) {
        if (username != null) {
            String namespace = SchoolPrincipal.parse(username).namespace();
            if (namespace != null) return namespace;
        }
        return certificates.isDemoAccount(username) ? SchoolId.DEMO : defaultSchool;
    }
}
