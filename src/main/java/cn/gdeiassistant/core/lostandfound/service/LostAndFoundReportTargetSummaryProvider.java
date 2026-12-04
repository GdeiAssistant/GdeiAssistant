package cn.gdeiassistant.core.lostandfound.service;

import cn.gdeiassistant.common.spi.ReportTargetSummary;
import cn.gdeiassistant.common.spi.ReportTargetSummaryProvider;
import cn.gdeiassistant.common.spi.ReportTargetSummarySupport;
import cn.gdeiassistant.core.lostandfound.mapper.LostAndFoundMapper;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Report summaries for lost-and-found items. Only the public title/description and state are
 * read; qq, wechat and phone stay private.
 */
@Component
public class LostAndFoundReportTargetSummaryProvider implements ReportTargetSummaryProvider {

    private final LostAndFoundMapper lostAndFoundMapper;

    public LostAndFoundReportTargetSummaryProvider(LostAndFoundMapper lostAndFoundMapper) {
        this.lostAndFoundMapper = lostAndFoundMapper;
    }

    @Override
    public String module() {
        return "lostandfound";
    }

    @Override
    public Map<String, ReportTargetSummary> loadSummaries(Collection<String> targetIds) {
        Map<String, Integer> idsByTarget = ReportTargetSummarySupport.numericIds(targetIds);
        if (idsByTarget.isEmpty()) {
            return Map.of();
        }
        List<Map<String, Object>> rows = lostAndFoundMapper.selectReportSummaries(
                ReportTargetSummarySupport.distinctIds(idsByTarget));
        Map<Integer, Map<String, Object>> rowsById = ReportTargetSummarySupport.indexRowsById(rows);
        Map<String, ReportTargetSummary> summaries = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : idsByTarget.entrySet()) {
            Map<String, Object> row = rowsById.get(entry.getValue());
            if (row == null) {
                continue;
            }
            // lostandfound.state: 0 searching, 1 recovered, 2 system-deleted.
            boolean visible = ReportTargetSummarySupport.intValue(row, "state") != 2;
            summaries.put(entry.getKey(), new ReportTargetSummary(
                    ReportTargetSummarySupport.string(row, "title"),
                    ReportTargetSummarySupport.string(row, "text"), visible));
        }
        return summaries;
    }
}
