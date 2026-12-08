package cn.gdeiassistant.core.schedulequery.service;

import cn.gdeiassistant.core.schedulequery.pojo.vo.SectionTimesVO;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SectionTimesServiceTest {

    private static SectionTimesVO parse(String xml) throws Exception {
        return SectionTimesService.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private static String config(String defaultCampus, String periods) {
        return "<SectionTimes version=\"v1\" effectiveFrom=\"2026-09-01\" reference=\"true\" defaultCampus=\""
                + defaultCampus + "\"><Campus id=\"a\" name=\"A\">" + periods + "</Campus></SectionTimes>";
    }

    private static String assertInvalid(String xml) {
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> parse(xml));
        assertTrue(e.getMessage().startsWith("section-times.xml is invalid"), e.getMessage());
        return e.getMessage();
    }

    @Test
    void seedFileIsLoadedAtStartup() {
        SectionTimesVO vo = new SectionTimesService().getSectionTimes();
        assertFalse(vo.isReference());
        assertEquals("Asia/Shanghai", vo.getTimeZone());
        assertEquals("haizhu", vo.getDefaultCampus());
        assertEquals(2, vo.getCampuses().size());
        SectionTimesVO.Campus haizhu = vo.getCampuses().get(0);
        assertEquals("海珠校区", haizhu.getName());
        assertEquals(10, haizhu.getPeriods().size());
        assertEquals("14:00", haizhu.getPeriods().get(4).getStart());
        assertEquals("13:50", vo.getCampuses().get(1).getPeriods().get(4).getStart());
        assertEquals("16:55", vo.getCampuses().get(1).getPeriods().get(7).getEnd());
        assertEquals("20:00", vo.getCampuses().get(1).getPeriods().get(9).getEnd());
    }

    @Test
    void validConfigParses() throws Exception {
        SectionTimesVO vo = parse(config("a", "<Period number=\"1\" start=\"08:30\" end=\"09:10\"/>"
                + "<Period number=\"3\" start=\"09:10\" end=\"09:50\"/>"));
        assertEquals(2, vo.getCampuses().get(0).getPeriods().size());
    }

    @Test
    void rejectsOverlap() {
        assertTrue(assertInvalid(config("a", "<Period number=\"1\" start=\"08:30\" end=\"09:10\"/>"
                + "<Period number=\"2\" start=\"09:00\" end=\"09:40\"/>")).contains("overlaps"));
    }

    @Test
    void rejectsStartNotBeforeEnd() {
        assertTrue(assertInvalid(config("a", "<Period number=\"1\" start=\"09:10\" end=\"09:10\"/>"))
                .contains("start must be before end"));
    }

    @Test
    void rejectsNonIncreasingNumbers() {
        assertTrue(assertInvalid(config("a", "<Period number=\"2\" start=\"08:30\" end=\"09:10\"/>"
                + "<Period number=\"1\" start=\"09:20\" end=\"10:00\"/>")).contains("strictly increasing"));
    }

    @Test
    void rejectsMissingDefaultCampus() {
        assertTrue(assertInvalid(config("missing", "<Period number=\"1\" start=\"08:30\" end=\"09:10\"/>"))
                .contains("defaultCampus"));
    }

    @Test
    void rejectsMalformedTime() {
        assertTrue(assertInvalid(config("a", "<Period number=\"1\" start=\"8.30\" end=\"09:10\"/>"))
                .contains("HH:mm"));
    }
}
