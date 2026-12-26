package cn.gdeiassistant.core.admin;

import cn.gdeiassistant.common.spi.ReportTargetSummary;
import cn.gdeiassistant.common.spi.ReportTargetSummaryProvider;
import cn.gdeiassistant.core.admin.mapper.AdminReportMapper;
import cn.gdeiassistant.core.admin.pojo.entity.ContentReportEntity;
import cn.gdeiassistant.core.admin.service.AdminReportContentService;
import cn.gdeiassistant.core.admin.service.AdminReportService;
import cn.gdeiassistant.core.social.exception.SocialException;
import cn.gdeiassistant.core.social.service.SocialIdentityService;
import cn.gdeiassistant.core.social.service.SocialReportTargetResolver;
import cn.gdeiassistant.core.user.pojo.entity.CampusAccountView;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminReportContentUnitTest {

    @Test
    void everySupportedModuleGetsASummaryFromOneBatchQuery() {
        FakeProvider secret = fake("secret", Map.of("11", ReportTargetSummary.of(null, "树洞正文")));
        FakeProvider express = fake("express", Map.of("12", ReportTargetSummary.of(null, "表白正文")));
        FakeProvider marketplace = fake("marketplace", Map.of("13", ReportTargetSummary.of("二手教材", "九成新")));
        FakeProvider lostandfound = fake("lostandfound", Map.of("14", ReportTargetSummary.of("校园卡", "在图书馆丢失")));
        FakeProvider topic = fake("topic", Map.of("15", ReportTargetSummary.of("期末复习", "求组队")));
        FakeProvider photograph = fake("photograph", Map.of("16", ReportTargetSummary.of("晚霞", "操场拍摄")));
        FakeProvider delivery = fake("delivery", Map.of("17", ReportTargetSummary.of("取快递", null)));
        FakeProvider dating = fake("dating", Map.of("18", ReportTargetSummary.of("小明", "找室友")));
        FakeProvider social = fake("social", Map.of("stu_social", ReportTargetSummary.of("社交昵称", null)));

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

        service(secret, express, marketplace, lostandfound, topic, photograph, delivery, dating, social)
                .enrich(reports);

        assertSummary(reports.get(0), "树洞正文");
        assertSummary(reports.get(1), "表白正文");
        assertSummary(reports.get(2), "二手教材 九成新");
        assertSummary(reports.get(3), "校园卡 在图书馆丢失");
        assertSummary(reports.get(4), "期末复习 求组队");
        assertSummary(reports.get(5), "晚霞 操场拍摄");
        assertSummary(reports.get(6), "取快递");
        assertSummary(reports.get(7), "小明 找室友");
        assertSummary(reports.get(8), "社交昵称");

        assertCalledOnce(secret, "11");
        assertCalledOnce(express, "12");
        assertCalledOnce(marketplace, "13");
        assertCalledOnce(lostandfound, "14");
        assertCalledOnce(topic, "15");
        assertCalledOnce(photograph, "16");
        assertCalledOnce(delivery, "17");
        assertCalledOnce(dating, "18");
        assertCalledOnce(social, "stu_social");
    }

    @Test
    void deletedTakenDownAndMissingTargetsAreMarkedMissingWithoutError() {
        FakeProvider secret = fake("secret", Map.of("21",
                ReportTargetSummary.hidden(null, "不应展示")));
        FakeProvider express = fake("express", Map.of());
        FakeProvider marketplace = fake("marketplace", Map.of("23",
                ReportTargetSummary.hidden("已下架商品", "不应展示")));
        FakeProvider lostandfound = fake("lostandfound", Map.of("24",
                ReportTargetSummary.hidden("已删除失物", "不应展示")));
        FakeProvider topic = fake("topic", Map.of());
        FakeProvider photograph = fake("photograph", Map.of());
        FakeProvider delivery = fake("delivery", Map.of("27",
                ReportTargetSummary.hidden("已删除订单", null)));
        FakeProvider dating = fake("dating", Map.of("28",
                ReportTargetSummary.hidden("已隐藏资料", "不应展示")));
        FakeProvider social = fake("social", Map.of());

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

        service(secret, express, marketplace, lostandfound, topic, photograph, delivery, dating, social)
                .enrich(reports);

        for (ContentReportEntity report : reports) {
            assertEquals(Boolean.FALSE, report.getTargetExists(), "module=" + report.getModule());
            assertNull(report.getTargetSummary(), "module=" + report.getModule());
        }
    }

    @Test
    void soldAndFoundTargetsStillCountAsExisting() {
        FakeProvider marketplace = fake("marketplace",
                Map.of("31", ReportTargetSummary.of("已售教材", "交易完成")));
        FakeProvider lostandfound = fake("lostandfound",
                Map.of("32", ReportTargetSummary.of("校园卡", "已找回")));

        List<ContentReportEntity> reports = List.of(
                report("marketplace", "31"),
                report("lostandfound", "32")
        );
        service(marketplace, lostandfound).enrich(reports);

        assertSummary(reports.get(0), "已售教材 交易完成");
        assertSummary(reports.get(1), "校园卡 已找回");
    }

    @Test
    void longTextIsTruncatedAtTheCodePointBoundary() {
        String longText = "长".repeat(300);
        FakeProvider express = fake("express", Map.of("41", ReportTargetSummary.of(null, longText)));

        ContentReportEntity report = report("express", "41");
        service(express).enrich(List.of(report));

        String summary = report.getTargetSummary();
        assertEquals(Boolean.TRUE, report.getTargetExists());
        assertEquals(AdminReportContentService.MAX_SUMMARY_LENGTH, summary.codePointCount(0, summary.length()));
        assertTrue(summary.endsWith("…"));
        assertTrue(summary.startsWith("长长长"));

        String emojiText = "😀".repeat(130);
        FakeProvider emojiExpress = fake("express", Map.of("41", ReportTargetSummary.of(null, emojiText)));
        report = report("express", "41");
        service(emojiExpress).enrich(List.of(report));
        assertEquals(AdminReportContentService.MAX_SUMMARY_LENGTH,
                report.getTargetSummary().codePointCount(0, report.getTargetSummary().length()));
        assertFalse(report.getTargetSummary().contains("\uFFFD"));
    }

    @Test
    void reportsForTheSameModuleAreFetchedInOneBatchAndInvalidIdsStayMissing() {
        FakeProvider secret = fake("secret", Map.of(
                "51", ReportTargetSummary.of(null, "第一条"),
                "52", ReportTargetSummary.of(null, "第二条")));
        FakeProvider express = fake("express", Map.of());

        List<ContentReportEntity> reports = List.of(
                report("secret", "51"),
                report("secret", "52"),
                report("secret", "not-a-number")
        );
        service(secret, express).enrich(reports);

        assertSummary(reports.get(0), "第一条");
        assertSummary(reports.get(1), "第二条");
        assertEquals(Boolean.FALSE, reports.get(2).getTargetExists());
        assertNull(reports.get(2).getTargetSummary());
        assertEquals(List.of(List.of("51", "52", "not-a-number")), secret.calls);
        assertTrue(express.calls.isEmpty());
    }

    @Test
    void hiddenSummaryWithTextIsStillReportedAsMissing() {
        FakeProvider marketplace = fake("marketplace", Map.of("56",
                ReportTargetSummary.hidden("仍在展示?", "已下架")));

        ContentReportEntity report = report("marketplace", "56");
        service(marketplace).enrich(List.of(report));

        assertEquals(Boolean.FALSE, report.getTargetExists());
        assertNull(report.getTargetSummary());
    }

    @Test
    void unknownModuleDoesNotClaimTheTargetIsGone() {
        FakeProvider secret = fake("secret", Map.of("61", ReportTargetSummary.of(null, "不应读取")));
        ContentReportEntity report = report("legacy_module", "61");
        service(secret).enrich(List.of(report));
        assertNull(report.getTargetSummary());
        assertNull(report.getTargetExists());
        assertTrue(secret.calls.isEmpty());
    }

    @Test
    void duplicateProvidersForTheSameModuleAreRejected() {
        assertThrows(IllegalStateException.class,
                () -> service(fake("secret", Map.of()), fake("secret", Map.of())));
    }

    @Test
    void reportQueryEnrichesThePageBeforeReturningIt() {
        AdminReportMapper reportMapper = mock(AdminReportMapper.class);
        List<ContentReportEntity> reports = new ArrayList<>(List.of(report("secret", "71")));
        when(reportMapper.selectReportPage(0, 0, 20)).thenReturn(reports);
        FakeProvider secret = fake("secret", Map.of("71", ReportTargetSummary.of(null, "列表摘要")));

        AdminReportService reportService = new AdminReportService(reportMapper, service(secret));
        List<ContentReportEntity> result = reportService.queryReports(0, 0, 20);

        assertSummary(result.get(0), "列表摘要");
    }

    private static AdminReportContentService service(FakeProvider... providers) {
        return new AdminReportContentService(List.of(providers), List.of());
    }

    private static FakeProvider fake(String module, Map<String, ReportTargetSummary> summaries) {
        return new FakeProvider(module, summaries);
    }

    private static void assertCalledOnce(FakeProvider provider, String... targetIds) {
        assertEquals(1, provider.calls.size(), "calls for " + provider.module());
        assertEquals(List.of(targetIds), provider.calls.get(0));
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

    @Test
    void onlyVisibleTargetsOfKnownModulesCanBeReported() {
        FakeProvider topic = new FakeProvider("topic", Map.of(
                "1", ReportTargetSummary.of("标题", "正文"),
                "2", ReportTargetSummary.hidden("标题", "正文")));
        AdminReportContentService service = new AdminReportContentService(List.of(topic), List.of());

        assertEquals("1", service.resolveVisibleTarget("topic", " 1 "));
        assertNull(service.resolveVisibleTarget("topic", "2"));
        assertNull(service.resolveVisibleTarget("topic", "3"));
        assertNull(service.resolveVisibleTarget("unknown", "1"));
        assertNull(service.resolveVisibleTarget("topic", " "));
    }

    @Test
    void usersAreReportedByPublicIdAndStoredByUsername() {
        FakeProvider social = new FakeProvider("social", Map.of("stu_1", ReportTargetSummary.of("昵称", null)));
        SocialIdentityService identities = mock(SocialIdentityService.class);
        CampusAccountView account = new CampusAccountView();
        account.setUsername("stu_1");
        when(identities.requireActiveByPublicId("public-1")).thenReturn(account);
        when(identities.requireActiveByPublicId("stu_1")).thenThrow(SocialException.userNotFound());
        AdminReportContentService service = new AdminReportContentService(
                List.of(social), List.of(new SocialReportTargetResolver(identities)));

        assertEquals("stu_1", service.resolveVisibleTarget("social", "public-1"));
        assertNull(service.resolveVisibleTarget("social", "stu_1"), "A username is not accepted from clients");
    }

    private static final class FakeProvider implements ReportTargetSummaryProvider {

        private final String module;
        private final Map<String, ReportTargetSummary> summaries;
        private final List<List<String>> calls = new ArrayList<>();

        private FakeProvider(String module, Map<String, ReportTargetSummary> summaries) {
            this.module = module;
            this.summaries = summaries;
        }

        @Override
        public String module() {
            return module;
        }

        @Override
        public Map<String, ReportTargetSummary> loadSummaries(Collection<String> targetIds) {
            calls.add(List.copyOf(targetIds));
            Map<String, ReportTargetSummary> result = new LinkedHashMap<>();
            for (String targetId : targetIds) {
                ReportTargetSummary summary = summaries.get(targetId);
                if (summary != null) {
                    result.put(targetId, summary);
                }
            }
            return result;
        }
    }
}
