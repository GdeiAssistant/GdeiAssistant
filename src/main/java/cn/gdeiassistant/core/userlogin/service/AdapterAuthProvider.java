package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.exception.commonexception.FeatureNotEnabledException;
import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.redis.usercertificate.AdapterSessionCache;
import cn.gdeiassistant.common.redis.usercertificate.AdapterSessionCache.Entry;
import cn.gdeiassistant.common.spi.campus.AuthProvider;
import cn.gdeiassistant.common.spi.campus.LegacyCampus;
import cn.gdeiassistant.common.spi.campus.SchoolPrincipal;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import cn.gdeiassistant.core.userdata.service.UserDataService;
import cn.gdeiassistant.integration.campusadapter.AdapterKind;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient.School;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient.Session;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

public final class AdapterAuthProvider implements AuthProvider {

    public static final int GRADE_TERMS_PER_YEAR = 2;
    private static final long MARGIN_MS = 5_000L;

    private final Logger logger;
    private final AdapterKind kind;
    private final SchoolDirectory directory;
    private final CampusAdapterClient client;
    private final UserDataService data;
    private final UserCertificateService certificates;
    private final AdapterSessionCache cache;
    private final long lockMs;
    private final SchoolHealthService health;
    private final long failureTtlMs;

    public AdapterAuthProvider(CampusProperties properties, CampusAdapterClient client,
                               UserDataService data, UserCertificateService certificates,
                               AdapterSessionCache cache, StringEncryptUtils encryption) {
        this(AdapterKind.ZFSOFT, properties, client, data, certificates, cache, encryption);
    }

    public AdapterAuthProvider(AdapterKind kind, CampusProperties properties, CampusAdapterClient client,
                               UserDataService data, UserCertificateService certificates,
                               AdapterSessionCache cache, StringEncryptUtils encryption) {
        this(kind, properties, client, data, certificates, cache, encryption, new SchoolDirectory(properties), null);
    }

    AdapterAuthProvider(AdapterKind kind, CampusProperties properties, CampusAdapterClient client,
                        UserDataService data, UserCertificateService certificates, AdapterSessionCache cache,
                        StringEncryptUtils encryption, SchoolDirectory directory, SchoolHealthService health) {
        this.health = health;
        this.kind = kind;
        // The logger category is part of the deployed log format.
        this.logger = kind == AdapterKind.ZFSOFT
                ? LoggerFactory.getLogger("cn.gdeiassistant.core.userlogin.service.ZfsoftAuthProvider")
                : LoggerFactory.getLogger(AdapterAuthProvider.class);
        this.directory = directory;
        if (properties.schools() != null && properties.schools().keySet().stream().anyMatch(this::supports)
                && !encryption.isActive()) {
            throw new IllegalStateException(kind.name + " requires active field encryption");
        }
        this.cache = cache;
        long timeoutMs = properties.adapters().get(kind).timeoutMs();
        lockMs = timeoutMs + MARGIN_MS;
        // An old session can still expire on the last call of a full grade query.
        failureTtlMs = GRADE_TERMS_PER_YEAR * timeoutMs + lockMs + MARGIN_MS;
        this.client = client;
        this.data = data;
        this.certificates = certificates;
    }

    @Override
    public String authType() { return kind.auth; }

    @Override
    public boolean supports(String schoolId) {
        return matches(directory.find(schoolId));
    }

    private boolean matches(SchoolDirectory.Entry entry) {
        return entry != null && entry.school().enabled() && authType().equals(entry.school().auth());
    }

    @Override
    public String authenticate(String sessionId, String principal, String rawUsername,
                               String password, boolean persistCredential) throws Exception {
        return authenticate(sessionId, principal, rawUsername, password, persistCredential, null);
    }

    String authenticate(String sessionId, String principal, String rawUsername, String password,
                        boolean persistCredential, String expected) throws Exception {
        SchoolPrincipal identity = SchoolPrincipal.parse(principal);
        String id = identity.namespace();
        var entry = directory.find(id);
        if (expected != null && (!matches(entry) || !expected.equals(entry.binding()))) {
            throw new SchoolCatalog.SchoolNotAvailableException();
        }
        if (!matches(entry) || !identity.rawUsername().equals(rawUsername) || !rawUsername.matches("[A-Za-z0-9]{4,20}")) {
            throw PasswordIncorrectException.ofKey("userlogin.loginCredentialsIncorrect");
        }
        Session session;
        try {
            session = login(school(id, entry), rawUsername, password);
            if (health != null && entry.dynamic()) health.record(id, entry.binding(), true);
        } catch (CampusAdapterClient.UpstreamChanged failure) {
            // Unreachable schools are left to the probe, which can tell them from an adapter outage.
            if (health != null && entry.dynamic()) health.record(id, entry.binding(), false);
            throw failure;
        } catch (PasswordIncorrectException rejected) {
            if (entry.dynamic()) checkBinding(id, entry);
            throw rejected;
        }
        checkBinding(id, entry);
        data.syncUserData(new User(principal, password), persistCredential);
        if (entry.dynamic()) {
            checkBinding(id, entry);
            certificates.saveBoundLogin(sessionId, principal, password, entry.binding());
        } else {
            certificates.saveUserLoginCertificate(sessionId, principal, password);
        }
        if (entry.school().academicEnabled()) {
            cache.save(sessionId, principal, entry.binding(), session.cookies(), session.cohortYear());
        }
        return session.canonicalUsername();
    }

    private void checkBinding(String id, SchoolDirectory.Entry entry) throws SchoolCatalog.SchoolNotAvailableException {
        if (!entry.binding().equals(directory.bindingFor(id))) throw new SchoolCatalog.SchoolNotAvailableException();
    }

    static School school(String id, SchoolDirectory.Entry entry) {
        var config = entry.school().connection();
        return new School(id, config.host(), config.port(), config.ssl(), config.captchaType(),
                config.loginUrlPath(), config.pathPrefix(), config.loginVariant());
    }

    private Session login(School school, String raw, String password)
            throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException {
        Session session;
        try {
            session = client.login(school, raw, password);
        } catch (CampusAdapterClient.SessionExpired invalid) {
            throw ServerErrorException.ofKey("userlogin.campusAuthUnavailable");
        }
        if (!raw.equals(session.canonicalUsername()) || session.cookies() == null || session.cookies().isBlank()) {
            logger.warn(kind.label + "适配器调用失败 schoolId={} operation=session error={}", school.id(),
                    PasswordIncorrectException.class.getSimpleName());
            throw PasswordIncorrectException.ofKey("userlogin.loginCredentialsIncorrect");
        }
        return session;
    }

    public interface Read<T, E extends Exception> {
        T fetch(CampusAdapterClient client, School school, Entry session)
                throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException, E;
    }

    private User owner(String id, String schoolId, String binding) {
        User user = LegacyCampus.academicUser(certificates, id, schoolId::equals);
        if (user == null || !binding.equals(directory.bindingFor(schoolId))
                || !schoolId.equals(SchoolPrincipal.parse(user.getUsername()).namespace())) throw new FeatureNotEnabledException();
        return user;
    }

    public <T, E extends Exception> T read(String id, String schoolId, Read<T, E> query)
            throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException, E {
        var entry = directory.find(schoolId);
        if (!matches(entry) || !entry.school().academicEnabled()) throw new FeatureNotEnabledException();
        String binding = entry.binding();
        String principal = owner(id, schoolId, binding).getUsername();
        School school = school(schoolId, entry);
        Entry cached = cache.get(id, principal, binding);
        if (cached != null) {
            try {
                return query.fetch(client, school, cached);
            } catch (CampusAdapterClient.SessionExpired expired) {
                // Restart the whole operation, including both grade terms, with one fresh session.
            }
        }
        Entry fresh = refresh(id, schoolId, school, principal, binding, cached);
        try {
            return query.fetch(client, school, fresh);
        } catch (CampusAdapterClient.SessionExpired expired) {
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
            User user = owner(id, schoolId, binding);
            if (!principal.equals(user.getUsername())) throw new FeatureNotEnabledException();
            if (current != null && !current.equals(stale)) return current;
            try {
                Session session = login(school, SchoolPrincipal.parse(principal).rawUsername(), user.getPassword());
                if (!binding.equals(directory.bindingFor(schoolId))) throw new FeatureNotEnabledException();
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
