package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.core.userlogin.repository.SchoolDirectoryMapper;
import cn.gdeiassistant.core.userlogin.repository.SchoolDirectoryMapper.Existing;
import cn.gdeiassistant.core.userlogin.repository.SchoolDirectoryMapper.Row;
import cn.gdeiassistant.core.userlogin.service.CampusProperties.AdapterSchool;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public record SchoolDiscoveryService(SchoolDirectoryMapper mapper, SchoolDirectory directory,
                                     Set<String> configuredNames, Clock clock) {
    public enum Result { ACCEPTED, ALREADY_AVAILABLE, UNSUPPORTED, LIMITED }

    private LocalDateTime now() {
        return LocalDateTime.ofEpochSecond(Math.floorDiv(clock.millis(), 1000), 0, ZoneOffset.UTC);
    }

    private boolean due(LocalDateTime last) {
        return last == null || last.isBefore(now().minusDays(7));
    }

    public void sync(String url) throws IOException {
        if (due(mapper.lastSync(false))) apply(SchoolWarehouse.download(url, directory));
    }

    void apply(SchoolWarehouse warehouse) {
        mapper.discovery(last -> {
            if (!due(last)) return null;
            mapper.replaceDomains(warehouse.domains(), now());
            var rows = mapper.discoveryRows();
            int limit = Math.min(rows.size() + 20, 500);
            for (var item : warehouse.candidates().entrySet()) {
                if (rows.size() >= limit) break;
                admit(rows, item.getKey().name(), item.getValue(), false);
            }
            return null;
        });
    }

    public Result submit(String url) {
        if (url == null || url.length() > 512) return Result.UNSUPPORTED;
        var uri = SchoolInstallation.parse(url);
        var installation = SchoolInstallation.normalize(uri, directory);
        if (installation == null) return Result.UNSUPPORTED;
        return mapper.discovery(last -> {
            String name = mapper.domainName(SchoolInstallation.domain(uri));
            return name == null ? Result.UNSUPPORTED : admit(mapper.discoveryRows(), name, installation, true);
        });
    }

    private Result admit(List<Existing> rows, String name, SchoolInstallation site, boolean student) {
        var connection = new AdapterSchool(site.host(), null, site.tls(), null, null, site.prefix());
        if (configuredNames.contains(name) || directory.configured(site.auth(), connection)) return Result.ALREADY_AVAILABLE;
        boolean pending = false;
        for (var existing : rows) {
            var row = existing.row();
            if (site.matches(row) || (name.equals(row.name()) && (existing.enabled() || existing.failures() < 3))) {
                if (existing.enabled()) return Result.ALREADY_AVAILABLE;
                pending = true;
            }
        }
        if (pending) return Result.ACCEPTED;
        if (rows.size() >= 500 || student && rows.stream().filter(Existing::recentStudent).count() >= 20) return Result.LIMITED;
        var row = new Row(allocate(rows), site.auth(), name, site.host(), null, site.tls(), site.prefix(), null, 1);
        mapper.insertCandidate(row, student ? "student" : "warehouse");
        rows.add(new Existing(row, false, 0, student));
        return Result.ACCEPTED;
    }

    private String allocate(List<Existing> rows) {
        var used = new HashSet<String>();
        for (var existing : rows) used.add(existing.row().id());
        for (int n = 0; n < 26 * 26 * 26; n++) {
            String id = new String(new char[]{(char) ('a' + n / 676), (char) ('a' + n / 26 % 26), (char) ('a' + n % 26)});
            if (directory.isDirectorySchool(id) && !used.contains(id)) return id;
        }
        throw new IllegalStateException("No free school id");
    }
}
