package cn.gdeiassistant.core.userlogin.service;

import cn.gdeiassistant.core.userlogin.repository.SchoolDirectoryMapper;
import cn.gdeiassistant.core.userlogin.repository.SchoolDirectoryMapper.Health;
import cn.gdeiassistant.integration.campusadapter.AdapterKind;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient.ProbeResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.Executor;

public record SchoolHealthService(SchoolDirectoryMapper mapper, SchoolDirectory directory, CampusProperties properties,
                                  Map<String, CampusAdapterClient> clients, Clock clock, Executor feedback) {
    private static final Logger LOG = LoggerFactory.getLogger(SchoolHealthService.class);
    private static final int[] RETRY_HOURS = {1, 6, 24, 48, 96, 168};

    private LocalDateTime now() {
        // Whole seconds survive every JDBC setting, and claims are compared for equality.
        return LocalDateTime.ofEpochSecond(Math.floorDiv(clock.millis(), 1000L), 0, ZoneOffset.UTC);
    }

    public void checkDue() {
        int remaining = 4;
        for (Health due : mapper.due(now())) {
            var row = due.row();
            SchoolDirectory.Entry entry;
            try {
                entry = directory.validate(row);
            } catch (IllegalStateException invalid) {
                continue;
            }
            if (entry == null) continue;
            var client = clients.get(row.auth() + "AdapterClient");
            var adapter = properties.adapters().get(AdapterKind.forAuth(row.auth()));
            // Long enough for this school and one control school.
            LocalDateTime lease = now().plusSeconds(adapter.timeoutMs() / 1000L * 2 + 60);
            Health claimed = mapper.change(row.id(), old -> old.equals(due) ? old.schedule(lease, old.result()) : null);
            if (claimed == null) continue;
            ProbeResult result = probe(client, row, entry);
            Health saved = mapper.change(row.id(), old -> old.equals(claimed) && now().isBefore(lease)
                    ? complete(old, result, now()) : null);
            changed(due.enabled(), saved);
            if (--remaining == 0) break;
        }
    }

    /** A dead uplink looks like a dead school, so an unreachable one needs a control school that answers now. */
    private ProbeResult probe(CampusAdapterClient client, SchoolDirectoryMapper.Row row, SchoolDirectory.Entry entry) {
        ProbeResult result = client.probe(AdapterAuthProvider.school(row.id(), entry));
        if (result != ProbeResult.UPSTREAM_UNAVAILABLE) return result;
        var peer = mapper.healthyPeer(row);
        var control = peer == null ? null : directory.find(peer.id());
        return control != null && client.probe(AdapterAuthProvider.school(peer.id(), control)) == ProbeResult.OK
                ? result : ProbeResult.INFRASTRUCTURE;
    }

    private Health complete(Health old, ProbeResult outcome, LocalDateTime time) {
        String reason = outcome.name();
        if (outcome == ProbeResult.INFRASTRUCTURE) return old.schedule(time.plusMinutes(30), reason);
        // A wrong adapter host policy rejects every school, so this never counts against one.
        if (outcome == ProbeResult.SCHOOL_NOT_ALLOWED) return old.schedule(time.plusHours(24), reason);
        // An anonymous page cannot establish that the authenticated flow works.
        if (outcome == ProbeResult.OK) {
            return new Health(old.row(), true, time.plusHours(48), 0, null, time, reason, old.strikes(), old.lastStrike());
        }
        int count = old.failures() + 1;
        int hours = RETRY_HOURS[Math.min(count, RETRY_HOURS.length) - 1];
        return new Health(old.row(), old.enabled() && count < 3, time.plusHours(hours), count,
                old.first() == null ? time : old.first(), old.passed(), reason, old.strikes(), old.lastStrike());
    }

    void record(String id, String binding, boolean success) {
        try {
            var time = now();
            feedback.execute(() -> {
                try {
                    changed(true, mapper.change(id, old -> applyFeedback(old, binding, success, time)));
                } catch (RuntimeException failure) {
                    LOG.warn("School health feedback failed id={}", id);
                }
            });
        } catch (RuntimeException rejected) {
            LOG.warn("School health feedback rejected id={}", id);
        }
    }

    private Health applyFeedback(Health old, String binding, boolean success, LocalDateTime time) {
        if (!old.enabled() || (success && old.strikes() == 0)) return null;
        if (!success && old.lastStrike() != null && time.isBefore(old.lastStrike().plusMinutes(30))) return null;
        var entry = directory.validate(old.row());
        if (entry == null || !binding.equals(entry.binding())) return null;
        boolean disable = !success && old.strikes() >= 2;
        return new Health(old.row(), !disable, disable ? time.plusDays(7) : old.next(),
                old.failures(), old.first(), old.passed(), disable ? "LOGIN_FAILURE" : old.result(),
                success || disable ? 0 : old.strikes() + 1, success || disable ? null : time);
    }

    private void changed(boolean enabled, Health saved) {
        if (saved != null && enabled != saved.enabled()) {
            LOG.info("School id={} enabled={} -> {} reason={}", saved.row().id(), enabled, saved.enabled(), saved.result());
            directory.refreshNow();
        }
    }
}
