package cn.gdeiassistant.core.photograph.service;

import cn.gdeiassistant.common.spi.ReportTargetSummary;
import cn.gdeiassistant.common.spi.ReportTargetSummaryProvider;
import cn.gdeiassistant.common.spi.ReportTargetSummarySupport;
import cn.gdeiassistant.core.photograph.mapper.PhotographMapper;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Report summaries for photograph posts. Photograph rows are physically deleted, so presence is
 * the visibility rule; only the public title/body is read.
 */
@Component
public class PhotographReportTargetSummaryProvider implements ReportTargetSummaryProvider {

    private final PhotographMapper photographMapper;

    public PhotographReportTargetSummaryProvider(PhotographMapper photographMapper) {
        this.photographMapper = photographMapper;
    }

    @Override
    public String module() {
        return "photograph";
    }

    @Override
    public Map<String, ReportTargetSummary> loadSummaries(Collection<String> targetIds) {
        Map<String, Integer> idsByTarget = ReportTargetSummarySupport.numericIds(targetIds);
        if (idsByTarget.isEmpty()) {
            return Map.of();
        }
        List<Map<String, Object>> rows = photographMapper.selectReportSummaries(
                ReportTargetSummarySupport.distinctIds(idsByTarget));
        Map<Integer, Map<String, Object>> rowsById = ReportTargetSummarySupport.indexRowsById(rows);
        Map<String, ReportTargetSummary> summaries = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : idsByTarget.entrySet()) {
            Map<String, Object> row = rowsById.get(entry.getValue());
            if (row == null) {
                continue;
            }
            summaries.put(entry.getKey(), new ReportTargetSummary(
                    ReportTargetSummarySupport.string(row, "title"),
                    ReportTargetSummarySupport.string(row, "text"), true));
        }
        return summaries;
    }
}
