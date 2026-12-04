package cn.gdeiassistant.core.secret.service;

import cn.gdeiassistant.common.spi.ReportTargetSummary;
import cn.gdeiassistant.common.spi.ReportTargetSummaryProvider;
import cn.gdeiassistant.common.spi.ReportTargetSummarySupport;
import cn.gdeiassistant.core.secret.mapper.SecretMapper;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Report summaries for anonymous secrets. Only the published body and state are read; the
 * author (username) is never selected.
 */
@Component
public class SecretReportTargetSummaryProvider implements ReportTargetSummaryProvider {

    private final SecretMapper secretMapper;

    public SecretReportTargetSummaryProvider(SecretMapper secretMapper) {
        this.secretMapper = secretMapper;
    }

    @Override
    public String module() {
        return "secret";
    }

    @Override
    public Map<String, ReportTargetSummary> loadSummaries(Collection<String> targetIds) {
        Map<String, Integer> idsByTarget = ReportTargetSummarySupport.numericIds(targetIds);
        if (idsByTarget.isEmpty()) {
            return Map.of();
        }
        List<Map<String, Object>> rows = secretMapper.selectReportSummaries(
                ReportTargetSummarySupport.distinctIds(idsByTarget));
        Map<Integer, Map<String, Object>> rowsById = ReportTargetSummarySupport.indexRowsById(rows);
        Map<String, ReportTargetSummary> summaries = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : idsByTarget.entrySet()) {
            Map<String, Object> row = rowsById.get(entry.getValue());
            if (row == null) {
                continue;
            }
            // secret_content.state: 0 published, 1 scheduled deletion, 2 system deletion.
            boolean visible = ReportTargetSummarySupport.intValue(row, "state") == 0;
            summaries.put(entry.getKey(), new ReportTargetSummary(null,
                    ReportTargetSummarySupport.string(row, "text"), visible));
        }
        return summaries;
    }
}
