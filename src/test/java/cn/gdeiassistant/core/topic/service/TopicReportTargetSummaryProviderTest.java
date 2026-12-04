package cn.gdeiassistant.core.topic.service;

import cn.gdeiassistant.common.spi.ReportTargetSummary;
import cn.gdeiassistant.core.topic.mapper.TopicMapper;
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

class TopicReportTargetSummaryProviderTest {

    private final TopicMapper mapper = mock(TopicMapper.class);
    private final TopicReportTargetSummaryProvider provider = new TopicReportTargetSummaryProvider(mapper);

    @Test
    void mapsPublicTopicAndBodyAndTreatsAMissingRowAsDeleted() {
        when(mapper.selectReportSummaries(anyList())).thenReturn(List.of(
                row("id", 15, "title", "期末复习", "text", "求组队")
        ));

        Map<String, ReportTargetSummary> summaries = provider.loadSummaries(List.of("15", "16"));

        assertEquals("topic", provider.module());
        assertEquals("期末复习", summaries.get("15").title());
        assertEquals("求组队", summaries.get("15").text());
        assertTrue(summaries.get("15").visible());
        assertFalse(summaries.containsKey("16"));
        verify(mapper).selectReportSummaries(argThat(ids ->
                ids.size() == 2 && ids.containsAll(List.of(15, 16))));
    }

    private static Map<String, Object> row(Object... keyValues) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            row.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return row;
    }
}
