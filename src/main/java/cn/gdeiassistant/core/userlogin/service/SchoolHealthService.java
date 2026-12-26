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
        return LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(clock.millis()), ZoneOffset.UTC);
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
            LocalDateTime lease = now().plusSeconds(adapter.timeoutMs() / 1000L + 60);
            Health claimed = mapper.change(row.id(), old -> old.equals(due) ? old.schedule(lease, old.result()) : null);
            if (claimed == null) continue;
            ProbeResult result = client.probe(AdapterAuthProvider.school(row.id(), entry));
            Health saved = mapper.change(row.id(), old -> old.equals(claimed) && now().isBefore(lease)
                    ? complete(old, result, now()) : null);
            changed(due.enabled(), saved);
            if (--remaining == 0) break;
        }
    }

    private Health complete(Health old, ProbeResult outcome, LocalDateTime time) {
        String reason = outcome.name();
        if (outcome == ProbeResult.INFRASTRUCTURE
                || outcome == ProbeResult.UPSTREAM_UNAVAILABLE && !mapper.peerPassed(old)) {
            return old.schedule(time.plusMinutes(30), reason);
        }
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
                    Health saved = mapper.change(id, old -> {
                        if (!old.enabled()) return null;
                        var entry = directory.validate(old.row());
                        if (entry == null || !binding.equals(entry.binding())) return null;
                        if (success && old.strikes() == 0) return null;
                        if (!success && old.lastStrike() != null && time.isBefore(old.lastStrike().plusMinutes(30))) return null;
                        boolean disable = !success && old.strikes() >= 2;
                        return new Health(old.row(), !disable, disable ? time.plusDays(7) : old.next(),
                                old.failures(), old.first(), old.passed(), disable ? "LOGIN_FAILURE" : old.result(),
                                success || disable ? 0 : old.strikes() + 1, success || disable ? null : time);
                    });
                    changed(true, saved);
                } catch (RuntimeException failure) {
                    LOG.warn("School health feedback failed id={}", id);
                }
            });
        } catch (RuntimeException rejected) {
            LOG.warn("School health feedback rejected id={}", id);
        }
    }

    private void changed(boolean enabled, Health saved) {
        if (saved != null && enabled != saved.enabled()) {
            LOG.info("School id={} enabled={} -> {} reason={}", saved.row().id(), enabled, saved.enabled(), saved.result());
            directory.refreshNow();
        }
    }
}
