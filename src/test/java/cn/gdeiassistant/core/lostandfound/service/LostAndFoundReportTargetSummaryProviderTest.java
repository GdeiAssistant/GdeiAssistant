package cn.gdeiassistant.core.lostandfound.service;

import cn.gdeiassistant.common.spi.ReportTargetSummary;
import cn.gdeiassistant.core.lostandfound.mapper.LostAndFoundMapper;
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

class LostAndFoundReportTargetSummaryProviderTest {

    private final LostAndFoundMapper mapper = mock(LostAndFoundMapper.class);
    private final LostAndFoundReportTargetSummaryProvider provider =
            new LostAndFoundReportTargetSummaryProvider(mapper);

    @Test
    void mapsPublicTitleAndDescriptionAndHidesSystemDeletedItems() {
        when(mapper.selectReportSummaries(anyList())).thenReturn(List.of(
                row("id", 24, "title", "校园卡", "text", "在图书馆丢失", "state", 0),
                row("id", 25, "title", "钥匙", "text", "已找回", "state", 1),
                row("id", 26, "title", "已删除失物", "text", "不应展示", "state", 2)
        ));

        Map<String, ReportTargetSummary> summaries =
                provider.loadSummaries(List.of("24", "25", "26", "27"));

        assertEquals("lostandfound", provider.module());
        assertEquals("校园卡", summaries.get("24").title());
        assertEquals("在图书馆丢失", summaries.get("24").text());
        assertTrue(summaries.get("24").visible());
        assertTrue(summaries.get("25").visible());
        assertFalse(summaries.get("26").visible());
        assertNull(summaries.get("27"));
        verify(mapper).selectReportSummaries(argThat(ids ->
                ids.size() == 4 && ids.containsAll(List.of(24, 25, 26, 27))));
    }

    private static Map<String, Object> row(Object... keyValues) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            row.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return row;
    }
}
