package cn.gdeiassistant.core.dating.service;

import cn.gdeiassistant.common.spi.ReportTargetSummary;
import cn.gdeiassistant.core.dating.mapper.DatingMapper;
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

class DatingReportTargetSummaryProviderTest {

    private final DatingMapper mapper = mock(DatingMapper.class);
    private final DatingReportTargetSummaryProvider provider = new DatingReportTargetSummaryProvider(mapper);

    @Test
    void mapsPublicNicknameAndBodyAndHidesUnpublishedProfiles() {
        when(mapper.selectReportSummaries(anyList())).thenReturn(List.of(
                row("id", 18, "title", "小明", "text", "找室友", "state", 1),
                row("id", 19, "title", "已隐藏资料", "text", "不应展示", "state", 0)
        ));

        Map<String, ReportTargetSummary> summaries = provider.loadSummaries(List.of("18", "19", "20"));

        assertEquals("dating", provider.module());
        assertEquals("小明", summaries.get("18").title());
        assertEquals("找室友", summaries.get("18").text());
        assertTrue(summaries.get("18").visible());
        assertFalse(summaries.get("19").visible());
        assertNull(summaries.get("20"));
        verify(mapper).selectReportSummaries(argThat(ids ->
                ids.size() == 3 && ids.containsAll(List.of(18, 19, 20))));
    }

    private static Map<String, Object> row(Object... keyValues) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            row.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return row;
    }
}
