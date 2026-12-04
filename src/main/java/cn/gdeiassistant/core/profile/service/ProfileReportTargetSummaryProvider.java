package cn.gdeiassistant.core.profile.service;

import cn.gdeiassistant.common.spi.ReportTargetSummary;
import cn.gdeiassistant.common.spi.ReportTargetSummaryProvider;
import cn.gdeiassistant.common.spi.ReportTargetSummarySupport;
import cn.gdeiassistant.core.profile.mapper.ProfileMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Report summaries for social targets, whose report target id is the profile's username. Only the
 * public nickname is read.
 */
@Component
public class ProfileReportTargetSummaryProvider implements ReportTargetSummaryProvider {

    private final ProfileMapper profileMapper;

    public ProfileReportTargetSummaryProvider(ProfileMapper profileMapper) {
        this.profileMapper = profileMapper;
    }

    @Override
    public String module() {
        return "social";
    }

    @Override
    public Map<String, ReportTargetSummary> loadSummaries(Collection<String> targetIds) {
        Map<String, String> idsByTarget = new LinkedHashMap<>();
        if (targetIds != null) {
            for (String raw : targetIds) {
                String value = ReportTargetSummarySupport.trimToNull(raw);
                if (value != null) {
                    idsByTarget.putIfAbsent(value, value);
                }
            }
        }
        if (idsByTarget.isEmpty()) {
            return Map.of();
        }
        List<Map<String, Object>> rows = profileMapper.selectReportSummaries(
                new ArrayList<>(idsByTarget.keySet()));
        Map<String, ReportTargetSummary> summaries = new LinkedHashMap<>();
        if (rows == null) {
            return summaries;
        }
        for (Map<String, Object> row : rows) {
            if (row == null) {
                continue;
            }
            String targetId = ReportTargetSummarySupport.string(row, "id");
            if (targetId != null) {
                summaries.put(targetId, new ReportTargetSummary(
                        ReportTargetSummarySupport.string(row, "title"), null, true));
            }
        }
        return summaries;
    }
}
