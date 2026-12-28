package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.spi.campus.SchoolId;
import cn.gdeiassistant.common.spi.campus.SchoolLoginBinding;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import cn.gdeiassistant.integration.campusadapter.AdapterKind;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ConfigurationProperties("campus")
public record CampusProperties(@DefaultValue(SchoolId.GDEI) String defaultSchool, Map<String, School> schools,
                               Adapters adapters) implements SchoolLoginBinding {
    private static final ObjectMapper JSON = new ObjectMapper();

    public CampusProperties(String defaultSchool, Map<String, School> schools) {
        this(defaultSchool, schools, null);
    }

    @ConstructorBinding
    public CampusProperties {
        if (schools != null) {
            schools = Collections.unmodifiableMap(new LinkedHashMap<>(schools));
            for (School school : schools.values()) {
                var kind = AdapterKind.forAuth(school.auth());
                if (kind == null) continue;
                if (adapters == null || adapters.get(kind) == null) {
                    throw new IllegalStateException("Missing " + kind.name + " adapter");
                }
                var connection = school.connection();
                if (connection == null || connection.host() == null || connection.host().isBlank()) {
                    throw new IllegalStateException("Missing " + kind.name + " school host");
                }
            }
        }
    }

    @Override
    public String bindingFor(String schoolId) {
        School school = schools == null ? null : schools.get(schoolId);
        if (school == null || school.connection() == null) return null;
        return binding(school);
    }

    static String binding(School school) {
        return school.auth() + ":" + StringEncryptUtils.sha256HexString(JSON.valueToTree(school.connection()).toString());
    }

    public boolean academicEnabled(String id) {
        School school = schools == null ? null : schools.get(id);
        return school != null && school.academicEnabled();
    }

    public record Adapters(Adapter zfsoft, Adapter qiangzhi, Adapter supwisdom) {
        public Adapters(Adapter zfsoft) { this(zfsoft, null, null); }

        @ConstructorBinding
        public Adapters {
            if (zfsoft != null) zfsoft.validate(AdapterKind.ZFSOFT);
            if (qiangzhi != null) qiangzhi.validate(AdapterKind.QIANGZHI);
            if (supwisdom != null) supwisdom.validate(AdapterKind.SUPWISDOM);
        }

        Adapter get(AdapterKind kind) {
            return switch (kind) {
                case ZFSOFT -> zfsoft;
                case QIANGZHI -> qiangzhi;
                case SUPWISDOM -> supwisdom;
            };
        }
    }

    public record Adapter(String baseUrl, String token, @DefaultValue("20000") int timeoutMs) {
        private void validate(AdapterKind kind) {
            if (baseUrl == null || baseUrl.isBlank() || token == null || token.strip().length() < 32 || timeoutMs <= 0) {
                throw new IllegalStateException("Invalid " + kind.name + " adapter URL, token or timeout");
            }
        }

        @Override public String toString() { return "Adapter[redacted]"; }
    }

    // Null extension fields must stay absent from the JSON hashed for existing ZFSoft logins.
    public record AdapterSchool(String host, Integer port, @DefaultValue("true") boolean ssl,
                                String captchaType, String loginUrlPath,
                                @JsonInclude(JsonInclude.Include.NON_NULL) String pathPrefix,
                                @JsonInclude(JsonInclude.Include.NON_NULL) String loginVariant) {
        public AdapterSchool(String host, Integer port, boolean ssl, String captchaType, String loginUrlPath,
                             String pathPrefix) {
            this(host, port, ssl, captchaType, loginUrlPath, pathPrefix, null);
        }

        @ConstructorBinding
        public AdapterSchool {
            if (port == null) port = ssl ? 443 : 80;
        }

        private AdapterSchool validated(AdapterKind kind) {
            if (pathPrefix != null && !pathPrefix.matches("(?:/(?![.]{1,2}(?:/|$))[A-Za-z0-9._~-]+){1,4}")) {
                throw new IllegalStateException("Invalid " + kind.name + " school path prefix");
            }
            if (port < 1 || port > 65535) throw new IllegalStateException("Invalid " + kind.name + " school port");
            if (kind == AdapterKind.QIANGZHI && loginVariant == null) {
                return new AdapterSchool(host, port, ssl, captchaType, loginUrlPath, pathPrefix, "encoded");
            }
            if (loginVariant != null && (kind != AdapterKind.QIANGZHI || !List.of("encoded", "sess").contains(loginVariant))) {
                throw new IllegalStateException("Invalid " + kind.name + " school login variant");
            }
            return this;
        }
    }

    public record School(String name, String auth, boolean enabled, List<String> capabilities,
                         AdapterSchool zfsoft, AdapterSchool qiangzhi, AdapterSchool supwisdom,
                         @DefaultValue("false") boolean experimental) {
        public School(String name, String auth, boolean enabled, List<String> capabilities, AdapterSchool zfsoft) {
            this(name, auth, enabled, capabilities, zfsoft, null, null, false);
        }

        public School(String name, String auth, boolean enabled, List<String> capabilities) {
            this(name, auth, enabled, capabilities, null);
        }

        @ConstructorBinding
        public School {
            if (zfsoft != null) zfsoft = zfsoft.validated(AdapterKind.ZFSOFT);
            if (qiangzhi != null) qiangzhi = qiangzhi.validated(AdapterKind.QIANGZHI);
            if (supwisdom != null) supwisdom = supwisdom.validated(AdapterKind.SUPWISDOM);
            capabilities = capabilities == null ? List.of() : List.copyOf(capabilities);
            if (AdapterKind.forAuth(auth) != null) {
                capabilities = capabilities.contains("academic") ? List.of("academic") : List.of();
            }
        }

        boolean academicEnabled() {
            return enabled && connection() != null && capabilities.contains("academic");
        }

        AdapterSchool connection() {
            var kind = AdapterKind.forAuth(auth);
            if (kind == null) return null;
            return switch (kind) {
                case ZFSOFT -> zfsoft;
                case QIANGZHI -> qiangzhi;
                case SUPWISDOM -> supwisdom;
            };
        }
    }
}
