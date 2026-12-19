package cn.gdeiassistant.common.spi.campus;

import cn.gdeiassistant.common.pojo.document.GradeDocument;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Supply a logged-in fixture with at least one graded year and one scheduled course. */
public abstract class AcademicProviderContractTest {

    protected abstract AcademicProvider provider();

    protected abstract String sessionId();

    protected abstract String expectedSchoolId();

    @Test
    void identifiesOneSchool() {
        assertThat(provider().schoolId()).isNotBlank().isEqualTo(expectedSchoolId());
    }

    @Test
    void latestYearCanBeRequestedByIndexWithTheSameGradesAndMetrics() throws Exception {
        AcademicProvider provider = provider();
        GradeDocument latest = provider.fetchGrades(sessionId(), -1);
        assertThat(latest.getGradeList()).isNotEmpty();
        int year = latest.getGradeList().size() - 1;
        GradeDocument explicit = provider.fetchGrades(sessionId(), year);

        assertThat(latest.getGradeList().get(year)).isNotEmpty().allSatisfy(grade -> {
            assertThat(grade.getGradeTerm()).isIn("1", "2");
            assertThat(grade.getGradeName()).isNotBlank();
        });
        assertThat(explicit.getGradeList().get(year)).usingRecursiveComparison()
                .isEqualTo(latest.getGradeList().get(year));
        assertThat(latest.getFirstTermGPAList().get(year)).isFinite().isEqualTo(explicit.getFirstTermGPAList().get(year));
        assertThat(latest.getSecondTermGPAList().get(year)).isFinite().isEqualTo(explicit.getSecondTermGPAList().get(year));
        assertThat(latest.getFirstTermIGPList().get(year)).isFinite().isEqualTo(explicit.getFirstTermIGPList().get(year));
        assertThat(latest.getSecondTermIGPList().get(year)).isFinite().isEqualTo(explicit.getSecondTermIGPList().get(year));
    }

    @Test
    void studentCoursesSupportWeekFilteringBeforeCustomCoursesAreMerged() throws Exception {
        var schedule = provider().fetchStudentSchedule(sessionId());
        assertThat(schedule.getScheduleList()).isNotEmpty().allSatisfy(course -> {
            assertThat(course.getIsCustom()).isNotEqualTo(true);
            assertThat(course.getScheduleName()).isNotBlank();
            assertThat(course.getScheduleLength()).isPositive();
            assertThat(course.getPosition()).isNotNegative();
            assertThat(course.getMinScheduleWeek()).isPositive();
            assertThat(course.getMaxScheduleWeek()).isGreaterThanOrEqualTo(course.getMinScheduleWeek());
        });
    }
}
