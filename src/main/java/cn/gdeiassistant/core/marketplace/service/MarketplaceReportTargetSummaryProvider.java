package cn.gdeiassistant.core.marketplace.service;

import cn.gdeiassistant.common.spi.ReportTargetSummary;
import cn.gdeiassistant.common.spi.ReportTargetSummaryProvider;
import cn.gdeiassistant.common.spi.ReportTargetSummarySupport;
import cn.gdeiassistant.core.marketplace.mapper.MarketplaceMapper;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Report summaries for second-hand marketplace items. Only the public title/description and the
 * state used by the marketplace pages are read; qq, phone and location stay private.
 */
@Component
public class MarketplaceReportTargetSummaryProvider implements ReportTargetSummaryProvider {

    private final MarketplaceMapper marketplaceMapper;

    public MarketplaceReportTargetSummaryProvider(MarketplaceMapper marketplaceMapper) {
        this.marketplaceMapper = marketplaceMapper;
    }

    @Override
    public String module() {
        return "marketplace";
    }

    @Override
    public Map<String, ReportTargetSummary> loadSummaries(Collection<String> targetIds) {
        Map<String, Integer> idsByTarget = ReportTargetSummarySupport.numericIds(targetIds);
        if (idsByTarget.isEmpty()) {
            return Map.of();
        }
        List<Map<String, Object>> rows = marketplaceMapper.selectReportSummaries(
                ReportTargetSummarySupport.distinctIds(idsByTarget));
        Map<Integer, Map<String, Object>> rowsById = ReportTargetSummarySupport.indexRowsById(rows);
        Map<String, ReportTargetSummary> summaries = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : idsByTarget.entrySet()) {
            Map<String, Object> row = rowsById.get(entry.getValue());
            if (row == null) {
                continue;
            }
            // ershou.state: 0 off shelf, 1 on sale, 2 sold, 3 system-deleted.
            int state = ReportTargetSummarySupport.intValue(row, "state");
            boolean visible = state == 1 || state == 2;
            summaries.put(entry.getKey(), new ReportTargetSummary(
                    ReportTargetSummarySupport.string(row, "title"),
                    ReportTargetSummarySupport.string(row, "text"), visible));
        }
        return summaries;
    }
}
