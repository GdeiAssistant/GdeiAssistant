package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.spi.campus.SchoolId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;
import java.util.Map;

@ConfigurationProperties("campus")
public record CampusProperties(@DefaultValue(SchoolId.GDEI) String defaultSchool, Map<String, School> schools,
                               Adapters adapters) {

    public CampusProperties(String defaultSchool, Map<String, School> schools) {
        this(defaultSchool, schools, null);
    }

    @ConstructorBinding
    public CampusProperties {
        if (schools != null) {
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
                               String captchaType, String loginUrlPath) {
        public ZfsoftSchool {
            if (port == null) port = ssl ? 443 : 80;
            if (port < 1 || port > 65535) throw new IllegalStateException("Invalid ZFSoft school port");
        }
    }

    public record School(String name, String auth, boolean enabled, List<String> capabilities, ZfsoftSchool zfsoft) {
        public School(String name, String auth, boolean enabled, List<String> capabilities) {
            this(name, auth, enabled, capabilities, null);
        }

        @ConstructorBinding
        public School {
            capabilities = capabilities == null || "zfsoft".equals(auth) ? List.of() : List.copyOf(capabilities);
        }
    }
}
