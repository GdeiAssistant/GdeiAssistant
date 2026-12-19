package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.spi.campus.SchoolId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;
import java.util.Map;

@ConfigurationProperties("campus")
public record CampusProperties(@DefaultValue(SchoolId.GDEI) String defaultSchool, Map<String, School> schools) {

    public record School(String name, String auth, boolean enabled, List<String> capabilities) {
        public School {
            capabilities = capabilities == null ? List.of() : List.copyOf(capabilities);
        }
    }
}
