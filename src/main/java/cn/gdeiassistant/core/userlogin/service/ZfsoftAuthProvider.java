package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.exception.commonexception.FeatureNotEnabledException;
import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.redis.usercertificate.ZfsoftSessionCache;
import cn.gdeiassistant.common.redis.usercertificate.ZfsoftSessionCache.Entry;
import cn.gdeiassistant.common.spi.campus.AuthProvider;
import cn.gdeiassistant.common.spi.campus.LegacyCampus;
import cn.gdeiassistant.common.spi.campus.SchoolPrincipal;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import cn.gdeiassistant.core.userdata.service.UserDataService;
import cn.gdeiassistant.integration.zfsoft.OkHttpZfsoftAdapterClient;
import cn.gdeiassistant.integration.zfsoft.ZfsoftAdapterClient;
import cn.gdeiassistant.integration.zfsoft.ZfsoftAdapterClient.School;
import cn.gdeiassistant.integration.zfsoft.ZfsoftAdapterClient.Session;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
@ConditionalOnProperty("campus.adapters.zfsoft.base-url")
public class ZfsoftAuthProvider implements AuthProvider {

    private static final Logger logger = LoggerFactory.getLogger(ZfsoftAuthProvider.class);
    public static final int GRADE_TERMS_PER_YEAR = 2;
    private static final long MARGIN_MS = 5_000L;

    private final CampusProperties properties;
    private final ZfsoftAdapterClient client;
    private final UserDataService data;
    private final UserCertificateService certificates;
    private final ZfsoftSessionCache cache;
    private final long lockMs;
    private final long failureTtlMs;

    @Bean
    static ZfsoftAdapterClient zfsoftAdapterClient(CampusProperties properties) {
        var adapter = properties.adapters().zfsoft();
        return new OkHttpZfsoftAdapterClient(adapter.baseUrl(), adapter.token(), adapter.timeoutMs());
    }

    public ZfsoftAuthProvider(CampusProperties properties, ZfsoftAdapterClient client,
                              UserDataService data, UserCertificateService certificates,
                              ZfsoftSessionCache cache, StringEncryptUtils encryption) {
        this.properties = properties;
        if (properties.schools() != null && properties.schools().keySet().stream().anyMatch(this::supports)
                && !encryption.isActive()) {
            throw new IllegalStateException("ZFSoft requires active field encryption");
        }
        this.cache = cache;
        long timeoutMs = properties.adapters().zfsoft().timeoutMs();
        lockMs = timeoutMs + MARGIN_MS;
        // An old session can still expire on the last call of a full grade query.
        failureTtlMs = GRADE_TERMS_PER_YEAR * timeoutMs + lockMs + MARGIN_MS;
        this.client = client;
        this.data = data;
        this.certificates = certificates;
    }

    @Override
    public String authType() { return "zfsoft"; }

    @Override
    public boolean supports(String schoolId) {
        var school = schoolId == null || properties.schools() == null ? null : properties.schools().get(schoolId);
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
        School school = school(identity.namespace());
        Session session = login(school, rawUsername, password);
        data.syncUserData(new User(principal, password), persistCredential);
        certificates.saveUserLoginCertificate(sessionId, principal, password);
        if (properties.academicEnabled(identity.namespace())) {
            cache.save(sessionId, principal, properties.bindingFor(identity.namespace()), session.cookies(), session.cohortYear());
        }
        return session.canonicalUsername();
    }

    private School school(String id) {
        var config = properties.schools().get(id).zfsoft();
        return new School(id, config.host(), config.port(), config.ssl(), config.captchaType(),
                config.loginUrlPath(), config.pathPrefix());
    }

    private Session login(School school, String raw, String password)
            throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException {
        Session session;
        try {
            session = client.login(school, raw, password);
        } catch (ZfsoftAdapterClient.SessionExpired invalid) {
            throw ServerErrorException.ofKey("userlogin.campusAuthUnavailable");
        }
        if (!raw.equals(session.canonicalUsername()) || session.cookies() == null || session.cookies().isBlank()) {
            logger.warn("正方适配器调用失败 schoolId={} operation=session error={}", school.id(),
                    PasswordIncorrectException.class.getSimpleName());
            throw PasswordIncorrectException.ofKey("userlogin.loginCredentialsIncorrect");
        }
        return session;
    }

    public interface Read<T, E extends Exception> {
        T fetch(ZfsoftAdapterClient client, School school, Entry session)
                throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException, E;
    }

    private User owner(String id, String schoolId) {
        User user = LegacyCampus.academicUser(certificates, id, schoolId::equals);
        if (user == null || !properties.academicEnabled(schoolId)
                || !schoolId.equals(SchoolPrincipal.parse(user.getUsername()).namespace())) throw new FeatureNotEnabledException();
        return user;
    }

    public <T, E extends Exception> T read(String id, String schoolId, Read<T, E> query)
            throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException, E {
        String principal = owner(id, schoolId).getUsername();
        School school = school(schoolId);
        String binding = properties.bindingFor(schoolId);
        Entry cached = cache.get(id, principal, binding);
        if (cached != null) {
            try {
                return query.fetch(client, school, cached);
            } catch (ZfsoftAdapterClient.SessionExpired expired) {
                // Restart the whole operation, including both grade terms, with one fresh session.
            }
        }
        Entry fresh = refresh(id, schoolId, school, principal, binding, cached);
        try {
            return query.fetch(client, school, fresh);
        } catch (ZfsoftAdapterClient.SessionExpired expired) {
            throw ServerErrorException.ofKey("userlogin.campusAuthUnavailable");
        }
    }

    private Entry refresh(String id, String schoolId, School school, String principal, String binding, Entry stale)
            throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException {
        String token = UUID.randomUUID().toString();
        boolean acquired = cache.tryRefresh(id, token, lockMs);
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(lockMs);
        try {
            Entry current = cache.get(id, principal, binding);
            while (!acquired && (current == null || current.equals(stale))) {
                if (System.nanoTime() >= deadline) throw NetWorkTimeoutException.ofKey("userlogin.campusAuthTimeout");
                Thread.sleep(50);
                current = cache.get(id, principal, binding);
            }
            User user = owner(id, schoolId);
            if (!principal.equals(user.getUsername())) throw new FeatureNotEnabledException();
            if (current != null && !current.equals(stale)) return current;
            try {
                Session session = login(school, SchoolPrincipal.parse(principal).rawUsername(), user.getPassword());
                return cache.save(id, principal, binding, session.cookies(), session.cohortYear());
            } catch (NetWorkTimeoutException | PasswordIncorrectException | ServerErrorException failure) {
                cache.failed(id, principal, binding, failure, failureTtlMs);
                throw failure;
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw NetWorkTimeoutException.ofKey("userlogin.campusAuthTimeout");
        } finally {
            if (acquired) cache.release(id, token);
        }
    }
}
