package cn.gdeiassistant.common.tools.utils;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WeekUtilsTest {
    private final TimeZone original = TimeZone.getDefault();

    @BeforeEach void useAServerZoneBehindCampus() {
        TimeZone.setDefault(TimeZone.getTimeZone("Etc/GMT+12"));
    }

    @AfterEach void restore() {
        TimeZone.setDefault(original);
        startOn(LocalDate.of(2024, 9, 1));
    }

    private static void startOn(LocalDate date) {
        WeekUtils weeks = new WeekUtils();
        weeks.setStartYear(date.getYear());
        weeks.setStartMonth(date.getMonthValue());
        weeks.setStartDate(date.getDayOfMonth());
    }

    @Test void countsWeeksByCampusDateWhateverTheServerZone() {
        LocalDate campusToday = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        startOn(campusToday);
        assertEquals(1, WeekUtils.getCurrentWeek());
        startOn(campusToday.minusWeeks(4));
        assertEquals(5, WeekUtils.getCurrentWeek());
    }

    @Test void staysWithinTheTermBounds() {
        LocalDate campusToday = LocalDate.now(ZoneId.of("Asia/Shanghai"));
        startOn(campusToday.plusWeeks(3));
        assertEquals(1, WeekUtils.getCurrentWeek());
        startOn(campusToday.minusWeeks(60));
        assertEquals(20, WeekUtils.getCurrentWeek());
    }
}
