package cn.gdeiassistant.core.profile.service;

import cn.gdeiassistant.common.spi.ReportTargetSummary;
import cn.gdeiassistant.core.profile.mapper.ProfileMapper;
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

class ProfileReportTargetSummaryProviderTest {

    private final ProfileMapper mapper = mock(ProfileMapper.class);
    private final ProfileReportTargetSummaryProvider provider = new ProfileReportTargetSummaryProvider(mapper);

    @Test
    void mapsThePublicNicknameForSocialTargets() {
        when(mapper.selectReportSummaries(anyList()))
                .thenReturn(List.of(row("id", "stu_social", "title", "社交昵称")));

        Map<String, ReportTargetSummary> summaries =
                provider.loadSummaries(List.of("stu_social", "deleted_user"));

        assertEquals("social", provider.module());
        assertEquals("社交昵称", summaries.get("stu_social").title());
        assertNull(summaries.get("stu_social").text());
        assertTrue(summaries.get("stu_social").visible());
        assertFalse(summaries.containsKey("deleted_user"));
        verify(mapper).selectReportSummaries(argThat(ids ->
                ids.size() == 2 && ids.containsAll(List.of("stu_social", "deleted_user"))));
    }

    @Test
    void blankTargetIdsDoNotQueryTheMapper() {
        assertTrue(provider.loadSummaries(List.of(" ", "")).isEmpty());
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
