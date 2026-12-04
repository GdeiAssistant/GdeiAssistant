package cn.gdeiassistant.core.marketplace.service;

import cn.gdeiassistant.common.spi.ReportTargetSummary;
import cn.gdeiassistant.core.marketplace.mapper.MarketplaceMapper;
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

class MarketplaceReportTargetSummaryProviderTest {

    private final MarketplaceMapper mapper = mock(MarketplaceMapper.class);
    private final MarketplaceReportTargetSummaryProvider provider =
            new MarketplaceReportTargetSummaryProvider(mapper);

    @Test
    void mapsPublicTitleAndDescriptionAndUsesMarketplaceStateVisibility() {
        when(mapper.selectReportSummaries(anyList())).thenReturn(List.of(
                row("id", 13, "title", "二手教材", "text", "九成新", "state", 1),
                row("id", 14, "title", "已售教材", "text", "交易完成", "state", 2),
                row("id", 15, "title", "已下架商品", "text", "不应展示", "state", 0),
                row("id", 16, "title", "系统删除", "text", "不应展示", "state", 3)
        ));

        Map<String, ReportTargetSummary> summaries =
                provider.loadSummaries(List.of("13", "14", "15", "16", "17"));

        assertEquals("marketplace", provider.module());
        assertEquals("二手教材", summaries.get("13").title());
        assertEquals("九成新", summaries.get("13").text());
        assertTrue(summaries.get("13").visible());
        assertEquals("已售教材", summaries.get("14").title());
        assertTrue(summaries.get("14").visible());
        assertFalse(summaries.get("15").visible());
        assertFalse(summaries.get("16").visible());
        assertNull(summaries.get("17"));
        verify(mapper).selectReportSummaries(argThat(ids ->
                ids.size() == 5 && ids.containsAll(List.of(13, 14, 15, 16, 17))));
    }

    private static Map<String, Object> row(Object... keyValues) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            row.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return row;
    }
}
