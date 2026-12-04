package cn.gdeiassistant.core.secret.service;

import cn.gdeiassistant.common.spi.ReportTargetSummary;
import cn.gdeiassistant.core.secret.mapper.SecretMapper;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SecretReportTargetSummaryProviderTest {

    private final SecretMapper mapper = mock(SecretMapper.class);
    private final SecretReportTargetSummaryProvider provider = new SecretReportTargetSummaryProvider(mapper);

    @Test
    void mapsPublicTextAndTreatsOnlyPublishedSecretsAsVisible() {
        when(mapper.selectReportSummaries(anyList())).thenReturn(List.of(
                row("id", 11, "text", "公开内容", "state", 0),
                row("id", 12, "text", "系统删除", "state", 2),
                row("id", 13, "text", "定时删除", "state", 1)
        ));

        Map<String, ReportTargetSummary> summaries =
                provider.loadSummaries(List.of("11", "12", "13", "14"));

        assertEquals("secret", provider.module());
        assertEquals("公开内容", summaries.get("11").text());
        assertTrue(summaries.get("11").visible());
        assertEquals("系统删除", summaries.get("12").text());
        assertFalse(summaries.get("12").visible());
        assertFalse(summaries.get("13").visible());
        assertNull(summaries.get("14"));
        verify(mapper).selectReportSummaries(argThat(ids ->
                ids.size() == 4 && ids.containsAll(List.of(11, 12, 13, 14))));
    }

    @Test
    void mysqlTinyintBooleanStateIsUnderstood() {
        when(mapper.selectReportSummaries(anyList())).thenReturn(List.of(
                row("id", 55, "text", "仍在展示", "state", false),
                row("id", 56, "text", "已下架", "state", true)
        ));

        Map<String, ReportTargetSummary> summaries = provider.loadSummaries(List.of("55", "56"));

        assertTrue(summaries.get("55").visible());
        assertFalse(summaries.get("56").visible());
    }

    @Test
    void invalidIdsDoNotQueryTheMapper() {
        assertTrue(provider.loadSummaries(List.of("not-a-number", "-1", " ")).isEmpty());
        verifyNoInteractions(mapper);
    }

    private static Map<String, Object> row(Object... keyValues) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            row.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return row;
    }
}
