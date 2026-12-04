package cn.gdeiassistant.core.dating.service;

import cn.gdeiassistant.common.spi.ReportTargetSummary;
import cn.gdeiassistant.common.spi.ReportTargetSummaryProvider;
import cn.gdeiassistant.common.spi.ReportTargetSummarySupport;
import cn.gdeiassistant.core.dating.mapper.DatingMapper;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Report summaries for roommate/dating profiles. Only the public nickname/body and visibility
 * state are read; qq and wechat stay private.
 */
@Component
public class DatingReportTargetSummaryProvider implements ReportTargetSummaryProvider {

    private final DatingMapper datingMapper;

    public DatingReportTargetSummaryProvider(DatingMapper datingMapper) {
        this.datingMapper = datingMapper;
    }

    @Override
    public String module() {
        return "dating";
    }

    @Override
    public Map<String, ReportTargetSummary> loadSummaries(Collection<String> targetIds) {
        Map<String, Integer> idsByTarget = ReportTargetSummarySupport.numericIds(targetIds);
        if (idsByTarget.isEmpty()) {
            return Map.of();
        }
        List<Map<String, Object>> rows = datingMapper.selectReportSummaries(
                ReportTargetSummarySupport.distinctIds(idsByTarget));
        Map<Integer, Map<String, Object>> rowsById = ReportTargetSummarySupport.indexRowsById(rows);
        Map<String, ReportTargetSummary> summaries = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : idsByTarget.entrySet()) {
            Map<String, Object> row = rowsById.get(entry.getValue());
            if (row == null) {
                continue;
            }
            // dating_profile.state: 0 hidden/off shelf, 1 visible.
            boolean visible = ReportTargetSummarySupport.intValue(row, "state") == 1;
            summaries.put(entry.getKey(), new ReportTargetSummary(
                    ReportTargetSummarySupport.string(row, "title"),
                    ReportTargetSummarySupport.string(row, "text"), visible));
        }
        return summaries;
    }
}
