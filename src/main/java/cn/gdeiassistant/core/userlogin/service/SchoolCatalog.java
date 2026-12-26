package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.spi.campus.AuthProvider;
import cn.gdeiassistant.common.spi.campus.SchoolId;
import cn.gdeiassistant.common.spi.campus.SchoolPrincipal;
import cn.gdeiassistant.core.demo.DemoAccount;
import cn.gdeiassistant.core.userlogin.pojo.dto.SchoolDTO;
import cn.gdeiassistant.core.userlogin.service.CampusProperties.School;
import cn.gdeiassistant.integration.campusadapter.AdapterKind;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@EnableConfigurationProperties({CampusProperties.class, SchoolDirectory.Options.class})
@Import(SchoolDirectory.class)
public class SchoolCatalog {

    private static final Map<String, String> RESERVED = Map.of(SchoolId.GDEI, "gdei-cas", SchoolId.DEMO, "demo");
    private final Map<String, AuthProvider> providers = new HashMap<>();
    private final List<SchoolDTO> schools;
    final Set<String> configuredNames;
    private final SchoolDirectory directory;
    private final Map<String, AdapterAuthProvider> adapters = new HashMap<>();

    public SchoolCatalog(CampusProperties properties, DemoAccount demo, List<AuthProvider> candidates) {
        this(properties, demo, candidates, new SchoolDirectory(properties));
    }

    @Autowired
    SchoolCatalog(CampusProperties properties, DemoAccount demo, List<AuthProvider> candidates, SchoolDirectory directory) {
        this.directory = directory;
        for (var kind : AdapterKind.values()) {
            if (!directory.uses(kind)) continue;
            var matches = candidates.stream().filter(p -> kind.auth.equals(p.authType())).toList();
            if (matches.size() != 1 || !(matches.get(0) instanceof AdapterAuthProvider adapter)) {
                throw new IllegalStateException("Expected one adapter auth provider for " + kind.name);
            }
            adapters.put(kind.auth, adapter);
        }
        if (!SchoolId.GDEI.equals(properties.defaultSchool())) {
            throw new IllegalStateException("Default school must be gdei");
        }
        Map<String, School> configured = properties.schools();
        if (configured == null) {
            configured = new LinkedHashMap<>();
            List<String> capabilities = List.of("academic", "card");
            configured.put(SchoolId.GDEI, new School("广东第二师范学院", "gdei-cas", true, capabilities));
            configured.put(SchoolId.DEMO, new School("Demo", "demo", demo.isEnabled(), capabilities));
        }
        configuredNames = configured.values().stream().map(School::name).filter(java.util.Objects::nonNull)
                .collect(Collectors.toUnmodifiableSet());
        List<SchoolDTO> enabled = new ArrayList<>();
        for (var entry : configured.entrySet()) {
            String id = entry.getKey();
            School school = entry.getValue();
            String auth = school.auth();
            if (!SchoolPrincipal.validSchoolId(id)) throw new IllegalStateException("Invalid school id: " + id);
            if (RESERVED.containsKey(id) && !RESERVED.get(id).equals(auth)) {
                throw new IllegalStateException("Reserved school auth mismatch: " + id);
            }
            if (auth == null || !RESERVED.containsValue(auth) && candidates.stream().noneMatch(p -> auth.equals(p.authType()))) {
                throw new IllegalStateException("Unknown school auth: " + id);
            }
            if (!school.enabled()) continue;
            var matches = candidates.stream().filter(p -> p.supports(id)).toList();
            if (matches.size() != 1 || !auth.equals(matches.get(0).authType())) {
                throw new IllegalStateException("Expected one matching auth provider for school: " + id);
            }
            if (SchoolId.DEMO.equals(id) && !demo.isEnabled()) continue;
            providers.put(id, matches.get(0));
            enabled.add(new SchoolDTO(id, school.name(), school.capabilities(), SchoolId.GDEI.equals(id),
                    school.experimental()));
        }
        if (!providers.containsKey(SchoolId.GDEI)) throw new IllegalStateException("Missing enabled default school");
        schools = List.copyOf(enabled);
    }

    public List<SchoolDTO> enabledSchools() {
        var additional = directory.additional();
        if (additional.isEmpty()) return schools;
        var result = new ArrayList<>(schools);
        additional.forEach((id, entry) -> result.add(new SchoolDTO(id, entry.school().name(),
                entry.school().capabilities(), false, true)));
        return List.copyOf(result);
    }

    public AdapterAuthProvider directoryAdapter(String id) {
        var entry = directory.find(id);
        return entry != null && entry.dynamic() ? adapters.get(entry.school().auth()) : null;
    }

    record Selection(AuthProvider provider, String binding) { }

    Selection provider(String id) throws SchoolNotAvailableException {
        AuthProvider provider = providers.get(id);
        if (provider != null) return new Selection(provider, null);
        var entry = directory.find(id);
        if (entry == null || !entry.dynamic()) throw new SchoolNotAvailableException();
        return new Selection(adapters.get(entry.school().auth()), entry.binding());
    }

    public static class SchoolNotAvailableException extends Exception { }
}
