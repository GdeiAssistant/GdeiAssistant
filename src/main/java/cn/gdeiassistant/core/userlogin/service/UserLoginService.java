package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.spi.campus.SchoolId;
import cn.gdeiassistant.common.spi.campus.SchoolPrincipal;
import cn.gdeiassistant.core.demo.DemoAccount;
import cn.gdeiassistant.core.userlogin.service.SchoolCatalog.SchoolNotAvailableException;
import cn.gdeiassistant.core.userlogin.service.SchoolCatalog.Selection;
import cn.gdeiassistant.integration.campusadapter.AdapterKind;
import org.springframework.stereotype.Service;

@Service
public class UserLoginService {

    /** Only this service can bind a validated identity to its authentication provider. */
    public static final class ResolvedLogin {
        private final String requestedSchool;
        private final String effectiveSchool;
        private final SchoolPrincipal identity;
        private final Selection selection;

        private ResolvedLogin(String requestedSchool, String effectiveSchool, SchoolPrincipal identity,
                              Selection selection) {
            this.requestedSchool = requestedSchool;
            this.effectiveSchool = effectiveSchool;
            this.identity = identity;
            this.selection = selection;
        }

        public String requestedSchool() { return requestedSchool; }
        public String effectiveSchool() { return effectiveSchool; }
        public String rawUsername() { return identity.rawUsername(); }
        public String principal() { return identity.value(); }
    }

    private final SchoolCatalog catalog;
    private final DemoAccount demoAccount;

    public UserLoginService(SchoolCatalog catalog, DemoAccount demoAccount) {
        this.catalog = catalog;
        this.demoAccount = demoAccount;
    }

    /** Resolve client input before checking the account throttle. */
    public ResolvedLogin resolveClientLogin(String requestedSchool, String username)
            throws PasswordIncorrectException, SchoolNotAvailableException {
        try {
            return resolve(requestedSchool, username, null);
        } catch (IllegalArgumentException invalid) {
            throw PasswordIncorrectException.ofKey("userlogin.loginCredentialsIncorrect");
        }
    }

    public void loginWithStoredPrincipal(String sessionId, String principal, String password) throws Exception {
        SchoolPrincipal stored = SchoolPrincipal.parse(principal);
        ResolvedLogin login = resolve(stored.namespace(), stored.rawUsername(), stored);
        // Batch credentials have no login certificate binding. Only session refresh can reuse an adapter password.
        if (AdapterKind.forAuth(login.selection.provider().authType()) != null) throw new SchoolNotAvailableException();
        userLogin(sessionId, login, password, true);
    }

    private ResolvedLogin resolve(String requested, String username, SchoolPrincipal stored)
            throws SchoolNotAvailableException, PasswordIncorrectException {
        String school = requested == null ? SchoolId.GDEI : requested;
        Selection selection = catalog.provider(school);
        SchoolPrincipal identity = stored == null ? SchoolPrincipal.compose(school, username) : stored;
        if (demoAccount.matches(identity.rawUsername())) {
            if (SchoolId.GDEI.equals(school)) {
                school = SchoolId.DEMO;
                selection = catalog.provider(school);
            } else if (!SchoolId.DEMO.equals(school)) {
                throw PasswordIncorrectException.ofKey("userlogin.loginCredentialsIncorrect");
            }
        } else if (SchoolId.DEMO.equals(school)) {
            throw PasswordIncorrectException.ofKey("userlogin.loginCredentialsIncorrect");
        }
        return new ResolvedLogin(requested, school, identity, selection);
    }

    public void userLogin(String sessionId, ResolvedLogin login, String password, boolean persistCredential) throws Exception {
        var provider = login.selection.provider();
        String canonical = provider instanceof AdapterAuthProvider adapter
                ? adapter.authenticate(sessionId, login.principal(), login.rawUsername(), password, persistCredential,
                        login.selection.binding())
                : provider.authenticate(sessionId, login.principal(), login.rawUsername(), password, persistCredential);
        if (!login.rawUsername().equals(canonical)) {
            throw PasswordIncorrectException.ofKey("userlogin.loginCredentialsIncorrect");
        }
    }
}
