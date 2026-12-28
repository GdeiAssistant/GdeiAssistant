package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.common.spi.campus.SchoolId;
import cn.gdeiassistant.common.spi.campus.SchoolLoginBinding;
import cn.gdeiassistant.common.spi.campus.SchoolPrincipal;
import cn.gdeiassistant.common.tools.utils.StringEncryptUtils;
import cn.gdeiassistant.core.userlogin.repository.SchoolDirectoryMapper;
import cn.gdeiassistant.core.userlogin.repository.SchoolDirectoryMapper.Row;
import cn.gdeiassistant.core.userlogin.service.CampusProperties.AdapterSchool;
import cn.gdeiassistant.core.userlogin.service.CampusProperties.School;
import cn.gdeiassistant.integration.campusadapter.AdapterKind;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.TransientDataAccessResourceException;

import java.time.Clock;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Pattern;

@Primary
public final class SchoolDirectory implements SchoolLoginBinding {
    @ConfigurationProperties("campus.directory")
    public record Options(@DefaultValue("false") boolean enabled, @DefaultValue("60") int refreshSeconds) {
        public Options {
            if (refreshSeconds <= 0) throw new IllegalStateException("campus.directory.refresh-seconds must be positive");
        }
    }

    record Entry(School school, String binding, boolean dynamic) { }

    private static final Logger LOG = LoggerFactory.getLogger(SchoolDirectory.class);
    private static final Pattern HOST = Pattern.compile("(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+edu\\.cn");
    private final Map<String, Entry> configured = new HashMap<>();
    private final CampusProperties.Adapters adapters;
    private final SchoolDirectoryMapper mapper;
    private final Clock clock;
    private final long interval;
    private final ReentrantLock refresh = new ReentrantLock();
    private volatile Map<String, Entry> snapshot;
    private volatile long nextRefresh = Long.MIN_VALUE;
    private boolean failed;

    SchoolDirectory(CampusProperties properties) {
        this(properties, new Options(false, 60), Optional.empty(), Optional.empty(), Optional.empty());
    }

    @Autowired
    SchoolDirectory(CampusProperties properties, Options options, Optional<SchoolDirectoryMapper> mapper,
                    Optional<StringEncryptUtils> encryption, Optional<Clock> clock) {
        if (options.enabled() && !encryption.map(StringEncryptUtils::isActive).orElse(false)) {
            throw new IllegalStateException("School directory requires active field encryption");
        }
        this.mapper = options.enabled() ? mapper.orElseThrow() : null;
        this.clock = clock.orElseGet(Clock::systemUTC);
        interval = options.refreshSeconds() * 1000L;
        adapters = properties.adapters();
        if (properties.schools() != null) properties.schools().forEach((id, school) ->
                configured.put(id, new Entry(school, properties.bindingFor(id), false)));
    }

    static boolean validHost(String host) {
        return host != null && host.length() <= 253 && HOST.matcher(host).matches();
    }

    private boolean reserved(String id) {
        return configured.containsKey(id) || SchoolId.GDEI.equals(id) || SchoolId.DEMO.equals(id);
    }

    @Override
    public boolean isDirectorySchool(String id) {
        return mapper != null && id != null && !reserved(id);
    }

    Entry find(String id) {
        if (!isDirectorySchool(id)) return configured.get(id);
        var schools = current();
        if (schools == null) throw new TransientDataAccessResourceException("School directory unavailable");
        return schools.get(id);
    }

    @Override
    public String bindingFor(String id) {
        Entry entry = find(id);
        return entry == null ? null : entry.binding();
    }

    boolean uses(AdapterKind kind) {
        return mapper != null && adapters != null && adapters.get(kind) != null;
    }

    boolean academicEnabled(String id) {
        Entry entry = find(id);
        return entry != null && entry.school().academicEnabled();
    }

    Map<String, Entry> additional() {
        var schools = current();
        return schools == null ? Map.of() : schools;
    }

    void refreshNow() {
        current(true);
    }

    private Map<String, Entry> current() {
        return current(false);
    }

    private Map<String, Entry> current(boolean force) {
        if (mapper == null) return Map.of();
        if (!force && clock.millis() < nextRefresh) return snapshot;
        // Only cold readers need to wait. Even a successfully loaded empty snapshot is authoritative.
        if (force || snapshot == null) refresh.lock();
        else if (!refresh.tryLock()) return snapshot;
        try {
            long started = clock.millis();
            if (!force && started < nextRefresh) return snapshot;
            try {
                snapshot = load();
                failed = false;
            } catch (RuntimeException unavailable) {
                if (!failed) LOG.warn("School directory refresh failed");
                failed = true;
            }
            nextRefresh = started + interval;
            return snapshot;
        } finally {
            refresh.unlock();
        }
    }

    private Map<String, Entry> load() {
        var schools = new TreeMap<String, Entry>();
        for (Row row : mapper.enabledSchools()) {
            try {
                Entry entry = validate(row);
                if (entry != null) schools.put(row.id(), entry);
            } catch (IllegalStateException invalid) {
                LOG.warn("Invalid directory school id={}", String.valueOf(row.id()).replaceAll("[\\p{Cntrl}]", "_"));
            }
        }
        return Collections.unmodifiableMap(schools);
    }

    Entry validate(Row row) {
        String id = row.id();
        if (reserved(id)) return null;
        AdapterKind kind = AdapterKind.forAuth(row.auth());
        if (!SchoolPrincipal.validSchoolId(id) || kind == null || !uses(kind)
                || row.name() == null || row.name().isBlank()
                || !validHost(row.host())) {
            throw new IllegalStateException();
        }
        var connection = new AdapterSchool(row.host(), row.port(), row.ssl(), null, null, row.pathPrefix(), row.loginVariant());
        School school = new School(row.name(), row.auth(), true, List.of("academic"),
                kind == AdapterKind.ZFSOFT ? connection : null, kind == AdapterKind.QIANGZHI ? connection : null,
                kind == AdapterKind.SUPWISDOM ? connection : null, true);
        if (configured(school.auth(), connection)) return null;
        return new Entry(school, CampusProperties.binding(school) + ":" + row.generation(), true);
    }

    boolean configured(String auth, AdapterSchool connection) {
        for (var entry : configured.values()) {
            if (!auth.equals(entry.school().auth())) continue;
            var other = entry.school().connection();
            if (other.host().equalsIgnoreCase(connection.host()) && other.port().equals(connection.port())
                    && Objects.equals(other.pathPrefix(), connection.pathPrefix())) return true;
        }
        return false;
    }
}
