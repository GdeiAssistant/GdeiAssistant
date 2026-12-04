package cn.gdeiassistant.core.delivery.service;

import cn.gdeiassistant.common.spi.ReportTargetSummary;
import cn.gdeiassistant.common.spi.ReportTargetSummaryProvider;
import cn.gdeiassistant.common.spi.ReportTargetSummarySupport;
import cn.gdeiassistant.core.delivery.mapper.DeliveryMapper;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Report summaries for delivery orders. Only the public task name and state are read; the phone,
 * pickup code and address are never selected.
 */
@Component
public class DeliveryReportTargetSummaryProvider implements ReportTargetSummaryProvider {

    private final DeliveryMapper deliveryMapper;

    public DeliveryReportTargetSummaryProvider(DeliveryMapper deliveryMapper) {
        this.deliveryMapper = deliveryMapper;
    }

    @Override
    public String module() {
        return "delivery";
    }

    @Override
    public Map<String, ReportTargetSummary> loadSummaries(Collection<String> targetIds) {
        Map<String, Integer> idsByTarget = ReportTargetSummarySupport.numericIds(targetIds);
        if (idsByTarget.isEmpty()) {
            return Map.of();
        }
        List<Map<String, Object>> rows = deliveryMapper.selectReportSummaries(
                ReportTargetSummarySupport.distinctIds(idsByTarget));
        Map<Integer, Map<String, Object>> rowsById = ReportTargetSummarySupport.indexRowsById(rows);
        Map<String, ReportTargetSummary> summaries = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : idsByTarget.entrySet()) {
            Map<String, Object> row = rowsById.get(entry.getValue());
            if (row == null) {
                continue;
            }
            // delivery_order.state: 0/1 in progress, 2 user-deleted, 3 system-deleted.
            int state = ReportTargetSummarySupport.intValue(row, "state");
            boolean visible = state == 0 || state == 1;
            summaries.put(entry.getKey(), new ReportTargetSummary(
                    ReportTargetSummarySupport.string(row, "title"), null, visible));
        }
        return summaries;
    }
}
