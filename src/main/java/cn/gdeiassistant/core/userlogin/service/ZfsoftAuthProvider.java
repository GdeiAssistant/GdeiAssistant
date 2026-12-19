package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.spi.campus.AuthProvider;
import cn.gdeiassistant.common.spi.campus.SchoolPrincipal;
import cn.gdeiassistant.core.userdata.service.UserDataService;
import cn.gdeiassistant.integration.zfsoft.OkHttpZfsoftAdapterClient;
import cn.gdeiassistant.integration.zfsoft.ZfsoftAdapterClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
@ConditionalOnProperty("campus.adapters.zfsoft.base-url")
public class ZfsoftAuthProvider implements AuthProvider {

    private final Map<String, CampusProperties.School> schools;
    private final ZfsoftAdapterClient client;
    private final UserDataService data;
    private final UserCertificateService certificates;

    @Bean
    static ZfsoftAdapterClient zfsoftAdapterClient(CampusProperties properties) {
        var adapter = properties.adapters().zfsoft();
        return new OkHttpZfsoftAdapterClient(adapter.baseUrl(), adapter.token(), adapter.timeoutMs());
    }

    public ZfsoftAuthProvider(CampusProperties properties, ZfsoftAdapterClient client,
                              UserDataService data, UserCertificateService certificates) {
        schools = properties.schools() == null ? Map.of() : Map.copyOf(properties.schools());
        this.client = client;
        this.data = data;
        this.certificates = certificates;
    }

    @Override
    public String authType() { return "zfsoft"; }

    @Override
    public boolean supports(String schoolId) {
        var school = schoolId == null ? null : schools.get(schoolId);
        return school != null && school.enabled() && authType().equals(school.auth());
    }

    @Override
    public String authenticate(String sessionId, String principal, String rawUsername,
                               String password, boolean persistCredential) throws Exception {
        SchoolPrincipal identity = SchoolPrincipal.parse(principal);
        if (!supports(identity.namespace()) || !identity.rawUsername().equals(rawUsername)
                || !rawUsername.matches("[A-Za-z0-9]{4,20}")) {
            throw PasswordIncorrectException.ofKey("userlogin.loginCredentialsIncorrect");
        }
        var config = schools.get(identity.namespace()).zfsoft();
        var school = new ZfsoftAdapterClient.School(config.host(), config.port(), config.ssl(),
                config.captchaType(), config.loginUrlPath());
        String canonical = client.login(school, rawUsername, password);
        if (!rawUsername.equals(canonical)) {
            throw PasswordIncorrectException.ofKey("userlogin.loginCredentialsIncorrect");
        }
        data.syncUserData(new User(principal, password), persistCredential);
        certificates.saveUserLoginCertificate(sessionId, principal, password);
        return canonical;
    }
}
