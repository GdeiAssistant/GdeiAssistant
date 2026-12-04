package cn.gdeiassistant.core.express.service;

import cn.gdeiassistant.common.spi.ReportTargetSummary;
import cn.gdeiassistant.common.spi.ReportTargetSummaryProvider;
import cn.gdeiassistant.common.spi.ReportTargetSummarySupport;
import cn.gdeiassistant.core.express.mapper.ExpressMapper;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Report summaries for confession posts. Express has no state column: a row either exists or the
 * post was physically deleted.
 */
@Component
public class ExpressReportTargetSummaryProvider implements ReportTargetSummaryProvider {

    private final ExpressMapper expressMapper;

    public ExpressReportTargetSummaryProvider(ExpressMapper expressMapper) {
        this.expressMapper = expressMapper;
    }

    @Override
    public String module() {
        return "express";
    }

    @Override
    public Map<String, ReportTargetSummary> loadSummaries(Collection<String> targetIds) {
        Map<String, Integer> idsByTarget = ReportTargetSummarySupport.numericIds(targetIds);
        if (idsByTarget.isEmpty()) {
            return Map.of();
        }
        List<Map<String, Object>> rows = expressMapper.selectReportSummaries(
                ReportTargetSummarySupport.distinctIds(idsByTarget));
        Map<Integer, Map<String, Object>> rowsById = ReportTargetSummarySupport.indexRowsById(rows);
        Map<String, ReportTargetSummary> summaries = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : idsByTarget.entrySet()) {
            Map<String, Object> row = rowsById.get(entry.getValue());
            if (row == null) {
                continue;
            }
            summaries.put(entry.getKey(), ReportTargetSummary.of(null,
                    ReportTargetSummarySupport.string(row, "text")));
        }
        return summaries;
    }
}
