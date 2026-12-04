package cn.gdeiassistant.core.admin;

import cn.gdeiassistant.core.admin.mapper.AdminReportContentMapper;
import cn.gdeiassistant.core.admin.mapper.AdminReportMapper;
import cn.gdeiassistant.core.admin.pojo.entity.ContentReportEntity;
import cn.gdeiassistant.core.admin.service.AdminReportContentService;
import cn.gdeiassistant.core.admin.service.AdminReportService;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminReportContentUnitTest {

    private final AdminReportContentMapper contentMapper = mock(AdminReportContentMapper.class);
    private final AdminReportContentService service = new AdminReportContentService(contentMapper);

    @Test
    void everySupportedModuleGetsASummaryFromOneBatchQuery() {
        when(contentMapper.selectSecretSummaries(anyList()))
                .thenReturn(List.of(row("id", 11, "text", "树洞正文", "state", 0)));
        when(contentMapper.selectExpressSummaries(anyList()))
                .thenReturn(List.of(row("id", 12, "text", "表白正文")));
        when(contentMapper.selectMarketplaceSummaries(anyList()))
                .thenReturn(List.of(row("id", 13, "title", "二手教材", "text", "九成新", "state", 1)));
        when(contentMapper.selectLostAndFoundSummaries(anyList()))
                .thenReturn(List.of(row("id", 14, "title", "校园卡", "text", "在图书馆丢失", "state", 0)));
        when(contentMapper.selectTopicSummaries(anyList()))
                .thenReturn(List.of(row("id", 15, "title", "期末复习", "text", "求组队")));
        when(contentMapper.selectPhotographSummaries(anyList()))
                .thenReturn(List.of(row("id", 16, "title", "晚霞", "text", "操场拍摄")));
        when(contentMapper.selectDeliverySummaries(anyList()))
                .thenReturn(List.of(row("id", 17, "title", "取快递", "state", 0)));
        when(contentMapper.selectDatingSummaries(anyList()))
                .thenReturn(List.of(row("id", 18, "title", "小明", "text", "找室友", "state", 1)));
        when(contentMapper.selectSocialSummaries(anyList()))
                .thenReturn(List.of(row("id", "stu_social", "title", "社交昵称")));

        List<ContentReportEntity> reports = List.of(
                report("secret", "11"),
                report("express", "12"),
                report("marketplace", "13"),
                report("lostandfound", "14"),
                report("topic", "15"),
                report("photograph", "16"),
                report("delivery", "17"),
                report("dating", "18"),
                report("social", "stu_social")
        );

        service.enrich(reports);

        assertSummary(reports.get(0), "树洞正文");
        assertSummary(reports.get(1), "表白正文");
        assertSummary(reports.get(2), "二手教材 九成新");
        assertSummary(reports.get(3), "校园卡 在图书馆丢失");
        assertSummary(reports.get(4), "期末复习 求组队");
        assertSummary(reports.get(5), "晚霞 操场拍摄");
        assertSummary(reports.get(6), "取快递");
        assertSummary(reports.get(7), "小明 找室友");
        assertSummary(reports.get(8), "社交昵称");

        verify(contentMapper).selectSecretSummaries(anyList());
        verify(contentMapper).selectExpressSummaries(anyList());
        verify(contentMapper).selectMarketplaceSummaries(anyList());
        verify(contentMapper).selectLostAndFoundSummaries(anyList());
        verify(contentMapper).selectTopicSummaries(anyList());
        verify(contentMapper).selectPhotographSummaries(anyList());
        verify(contentMapper).selectDeliverySummaries(anyList());
        verify(contentMapper).selectDatingSummaries(anyList());
        verify(contentMapper).selectSocialSummaries(anyList());
    }

    @Test
    void deletedTakenDownAndMissingTargetsAreMarkedMissingWithoutError() {
        when(contentMapper.selectSecretSummaries(anyList()))
                .thenReturn(List.of(row("id", 21, "text", "不应展示", "state", 2)));
        when(contentMapper.selectMarketplaceSummaries(anyList()))
                .thenReturn(List.of(row("id", 23, "title", "已下架商品", "text", "不应展示", "state", 0)));
        when(contentMapper.selectLostAndFoundSummaries(anyList()))
                .thenReturn(List.of(row("id", 24, "title", "已删除失物", "text", "不应展示", "state", 2)));
        when(contentMapper.selectDeliverySummaries(anyList()))
                .thenReturn(List.of(row("id", 27, "title", "已删除订单", "state", 3)));
        when(contentMapper.selectDatingSummaries(anyList()))
                .thenReturn(List.of(row("id", 28, "title", "已隐藏资料", "text", "不应展示", "state", 0)));
        // express / topic / photograph 为物理删除，查询无行；social 的目标账号不存在。
        when(contentMapper.selectExpressSummaries(anyList())).thenReturn(List.of());
        when(contentMapper.selectTopicSummaries(anyList())).thenReturn(List.of());
        when(contentMapper.selectPhotographSummaries(anyList())).thenReturn(List.of());
        when(contentMapper.selectSocialSummaries(anyList())).thenReturn(List.of());

        List<ContentReportEntity> reports = List.of(
                report("secret", "21"),
                report("express", "22"),
                report("marketplace", "23"),
                report("lostandfound", "24"),
                report("topic", "25"),
                report("photograph", "26"),
                report("delivery", "27"),
                report("dating", "28"),
                report("social", "deleted_user")
        );

        service.enrich(reports);

        for (ContentReportEntity report : reports) {
            assertEquals(Boolean.FALSE, report.getTargetExists(), "module=" + report.getModule());
            assertNull(report.getTargetSummary(), "module=" + report.getModule());
        }
    }

    @Test
    void soldAndFoundTargetsStillCountAsExisting() {
        when(contentMapper.selectMarketplaceSummaries(anyList()))
                .thenReturn(List.of(row("id", 31, "title", "已售教材", "text", "交易完成", "state", 2)));
        when(contentMapper.selectLostAndFoundSummaries(anyList()))
                .thenReturn(List.of(row("id", 32, "title", "校园卡", "text", "已找回", "state", 1)));

        List<ContentReportEntity> reports = List.of(
                report("marketplace", "31"),
                report("lostandfound", "32")
        );
        service.enrich(reports);

        assertSummary(reports.get(0), "已售教材 交易完成");
        assertSummary(reports.get(1), "校园卡 已找回");
    }

    @Test
    void longTextIsTruncatedAtTheCodePointBoundary() {
        String longText = "长".repeat(300);
        when(contentMapper.selectExpressSummaries(anyList()))
                .thenReturn(List.of(row("id", 41, "text", longText)));

        ContentReportEntity report = report("express", "41");
        service.enrich(List.of(report));

        String summary = report.getTargetSummary();
        assertEquals(Boolean.TRUE, report.getTargetExists());
        assertEquals(AdminReportContentService.MAX_SUMMARY_LENGTH, summary.codePointCount(0, summary.length()));
        assertTrue(summary.endsWith("…"));
        assertTrue(summary.startsWith("长长长"));

        String emojiText = "😀".repeat(130);
        report = report("express", "41");
        when(contentMapper.selectExpressSummaries(anyList()))
                .thenReturn(List.of(row("id", 41, "text", emojiText)));
        service.enrich(List.of(report));
        assertEquals(AdminReportContentService.MAX_SUMMARY_LENGTH,
                report.getTargetSummary().codePointCount(0, report.getTargetSummary().length()));
        assertFalse(report.getTargetSummary().contains("\uFFFD"));
    }

    @Test
    void mysqlTinyintBooleanStateIsUnderstood() {
        when(contentMapper.selectSecretSummaries(anyList()))
                .thenReturn(List.of(
                        row("id", 55, "text", "仍在展示", "state", false),
                        row("id", 56, "text", "已下架", "state", true)
                ));

        List<ContentReportEntity> reports = List.of(
                report("secret", "55"),
                report("secret", "56")
        );
        service.enrich(reports);

        assertSummary(reports.get(0), "仍在展示");
        assertEquals(Boolean.FALSE, reports.get(1).getTargetExists());
    }

    @Test
    void reportsForTheSameModuleAreFetchedInOneBatchAndInvalidIdsStayMissing() {
        when(contentMapper.selectSecretSummaries(anyList()))
                .thenReturn(List.of(
                        row("id", 51, "text", "第一条", "state", 0),
                        row("id", 52, "text", "第二条", "state", 0)
                ));

        List<ContentReportEntity> reports = List.of(
                report("secret", "51"),
                report("secret", "52"),
                report("secret", "not-a-number")
        );
        service.enrich(reports);

        assertSummary(reports.get(0), "第一条");
        assertSummary(reports.get(1), "第二条");
        assertEquals(Boolean.FALSE, reports.get(2).getTargetExists());
        assertNull(reports.get(2).getTargetSummary());
        verify(contentMapper).selectSecretSummaries(argThatIds(51, 52));
        verify(contentMapper, never()).selectExpressSummaries(anyList());
    }

    @Test
    void unknownModuleDoesNotClaimTheTargetIsGone() {
        ContentReportEntity report = report("legacy_module", "61");
        service.enrich(List.of(report));
        assertNull(report.getTargetSummary());
        assertNull(report.getTargetExists());
        verify(contentMapper, never()).selectSecretSummaries(anyList());
    }

    @Test
    void reportQueryEnrichesThePageBeforeReturningIt() {
        AdminReportMapper reportMapper = mock(AdminReportMapper.class);
        List<ContentReportEntity> reports = new ArrayList<>(List.of(report("secret", "71")));
        when(reportMapper.selectReportPage(0, 0, 20)).thenReturn(reports);
        when(contentMapper.selectSecretSummaries(anyList()))
                .thenReturn(List.of(row("id", 71, "text", "列表摘要", "state", 0)));

        AdminReportService reportService = new AdminReportService(reportMapper, service);
        List<ContentReportEntity> result = reportService.queryReports(0, 0, 20);

        assertSummary(result.get(0), "列表摘要");
    }

    private static void assertSummary(ContentReportEntity report, String expected) {
        assertEquals(Boolean.TRUE, report.getTargetExists(), "module=" + report.getModule());
        assertEquals(expected, report.getTargetSummary(), "module=" + report.getModule());
    }

    private static ContentReportEntity report(String module, String targetId) {
        ContentReportEntity report = new ContentReportEntity();
        report.setModule(module);
        report.setTargetId(targetId);
        return report;
    }

    private static Map<String, Object> row(Object... keyValues) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            row.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return row;
    }

    private static List<Integer> argThatIds(Integer... ids) {
        return org.mockito.ArgumentMatchers.argThat(values ->
                values != null && values.size() == ids.length && values.containsAll(List.of(ids)));
    }
}
