package cn.gdeiassistant.core.delivery.service;

import cn.gdeiassistant.common.spi.ReportTargetSummary;
import cn.gdeiassistant.core.delivery.mapper.DeliveryMapper;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DeliveryReportTargetSummaryProviderTest {

    private final DeliveryMapper mapper = mock(DeliveryMapper.class);
    private final DeliveryReportTargetSummaryProvider provider =
            new DeliveryReportTargetSummaryProvider(mapper);

    @Test
    void mapsOnlyTheTaskTitleAndUsesDeliveryStateVisibility() {
        when(mapper.selectReportSummaries(anyList())).thenReturn(List.of(
                row("id", 17, "title", "取快递", "state", 0),
                row("id", 18, "title", "已接单", "state", 1),
                row("id", 19, "title", "用户删除", "state", 2),
                row("id", 20, "title", "系统删除", "state", 3)
        ));

        Map<String, ReportTargetSummary> summaries =
                provider.loadSummaries(List.of("17", "18", "19", "20", "21"));

        assertEquals("delivery", provider.module());
        assertEquals("取快递", summaries.get("17").title());
        assertNull(summaries.get("17").text());
        assertTrue(summaries.get("17").visible());
        assertTrue(summaries.get("18").visible());
        assertFalse(summaries.get("19").visible());
        assertFalse(summaries.get("20").visible());
        assertNull(summaries.get("21"));
        verify(mapper).selectReportSummaries(argThat(ids ->
                ids.size() == 5 && ids.containsAll(List.of(17, 18, 19, 20, 21))));
    }

    private static Map<String, Object> row(Object... keyValues) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            row.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return row;
    }
}
