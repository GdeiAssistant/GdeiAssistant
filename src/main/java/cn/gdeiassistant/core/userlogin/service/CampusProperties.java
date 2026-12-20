package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.spi.campus.SchoolId;
import cn.gdeiassistant.common.spi.campus.SchoolLoginBinding;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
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
                if (!"zfsoft".equals(school.auth())) continue;
                if (adapters == null || adapters.zfsoft() == null) {
                    throw new IllegalStateException("Missing ZFSoft adapter");
                }
                if (school.zfsoft() == null || school.zfsoft().host() == null || school.zfsoft().host().isBlank()) {
                    throw new IllegalStateException("Missing ZFSoft school host");
                }
            }
        }
    }

    @Override
    public String bindingFor(String schoolId) {
        School school = schools == null ? null : schools.get(schoolId);
        if (school == null || !"zfsoft".equals(school.auth())) return null;
        return school.auth() + ":" + StringEncryptUtils.sha256HexString(JSON.valueToTree(school.zfsoft()).toString());
    }

    public boolean academicEnabled(String id) {
        School school = schools == null ? null : schools.get(id);
        return school != null && school.enabled() && "zfsoft".equals(school.auth())
                && school.capabilities().contains("academic");
    }

    public record Adapters(ZfsoftAdapter zfsoft) { }

    public record ZfsoftAdapter(String baseUrl, String token, @DefaultValue("20000") int timeoutMs) {
        public ZfsoftAdapter {
            if (baseUrl == null || baseUrl.isBlank() || token == null || token.strip().length() < 32 || timeoutMs <= 0) {
                throw new IllegalStateException("Invalid ZFSoft adapter URL, token or timeout");
            }
        }

        @Override public String toString() { return "ZfsoftAdapter[redacted]"; }
    }

    public record ZfsoftSchool(String host, Integer port, @DefaultValue("true") boolean ssl,
                               String captchaType, String loginUrlPath,
                               @JsonInclude(JsonInclude.Include.NON_NULL) String pathPrefix) {
        public ZfsoftSchool {
            if (pathPrefix != null && !pathPrefix.matches("(?:/(?![.]{1,2}(?:/|$))[A-Za-z0-9._~-]+){1,4}")) {
                throw new IllegalStateException("Invalid ZFSoft school path prefix");
            }
            if (port == null) port = ssl ? 443 : 80;
            if (port < 1 || port > 65535) throw new IllegalStateException("Invalid ZFSoft school port");
        }
    }

    public record School(String name, String auth, boolean enabled, List<String> capabilities, ZfsoftSchool zfsoft,
                         @DefaultValue("false") boolean experimental) {
        public School(String name, String auth, boolean enabled, List<String> capabilities, ZfsoftSchool zfsoft) {
            this(name, auth, enabled, capabilities, zfsoft, false);
        }

        public School(String name, String auth, boolean enabled, List<String> capabilities) {
            this(name, auth, enabled, capabilities, null);
        }

        @ConstructorBinding
        public School {
            capabilities = capabilities == null ? List.of() : List.copyOf(capabilities);
            if ("zfsoft".equals(auth)) capabilities = capabilities.contains("academic") ? List.of("academic") : List.of();
        }
    }
}
