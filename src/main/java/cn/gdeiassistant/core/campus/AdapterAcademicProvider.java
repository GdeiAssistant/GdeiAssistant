package cn.gdeiassistant.core.campus;

import cn.gdeiassistant.common.config.CampusAdapterConfigured;
import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.common.exception.queryexception.NotAvailableConditionException;
import cn.gdeiassistant.common.pojo.document.GradeDocument;
import cn.gdeiassistant.common.pojo.document.ScheduleDocument;
import cn.gdeiassistant.common.pojo.entity.Grade;
import cn.gdeiassistant.common.pojo.entity.Schedule;
import cn.gdeiassistant.common.spi.campus.AcademicProvider;
import cn.gdeiassistant.common.spi.campus.AcademicProviderRegistry;
import cn.gdeiassistant.common.tools.utils.ScheduleUtils;
import cn.gdeiassistant.core.userlogin.service.AdapterAuthProvider;
import cn.gdeiassistant.core.userlogin.service.CampusProperties;
import cn.gdeiassistant.core.userlogin.service.SchoolCatalog;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient.Course;
import cn.gdeiassistant.integration.campusadapter.CampusAdapterClient.GradeRow;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public record AdapterAcademicProvider(String schoolId, AdapterAuthProvider auth, Clock clock) implements AcademicProvider {
    private static final Clock CLOCK = Clock.system(ZoneId.of("Asia/Shanghai"));

    @Component
    @ConditionalOnProperty("campus.directory.enabled")
    record DirectorySchools(SchoolCatalog catalog) implements AcademicProviderRegistry.DynamicSource {
        @Override
        public AcademicProvider forSchool(String id) {
            var auth = catalog.directoryAdapter(id);
            return auth == null ? null : new AdapterAcademicProvider(id, auth, CLOCK);
        }
    }

    @Component
    @Conditional(CampusAdapterConfigured.class)
    record Schools(CampusProperties properties, AdapterAuthProvider... adapters) implements AcademicProviderRegistry.Source {
        @Override
        public List<AcademicProvider> providers() {
            if (properties.schools() == null) return List.of();
            List<AcademicProvider> providers = new ArrayList<>();
            for (var auth : adapters) {
                properties.schools().keySet().stream().filter(auth::supports).filter(properties::academicEnabled)
                        .forEach(id -> providers.add(new AdapterAcademicProvider(id, auth, CLOCK)));
            }
            return List.copyOf(providers);
        }
    }

    @Override public boolean usesCache() { return false; }

    private static int academicYear(LocalDate date) {
        return date.getMonthValue() >= 8 ? date.getYear() : date.getYear() - 1;
    }

    @Override
    public GradeDocument fetchGrades(String sessionId, int year) throws NetWorkTimeoutException,
            PasswordIncorrectException, ServerErrorException, NotAvailableConditionException {
        LocalDate date = LocalDate.now(clock);
        return auth.<GradeDocument, NotAvailableConditionException>read(sessionId, schoolId, (client, school, session) -> {
            Integer cohort = session.cohortYear();
            if (cohort == null || cohort < date.getYear() - 20 || cohort > academicYear(date)
                    || year < -1 || year > academicYear(date) - cohort) {
                throw NotAvailableConditionException.ofKey("grade.currentYearUnavailable");
            }
            int index = year == -1 ? academicYear(date) - cohort : year;
            int start = cohort + index;
            List<Grade> grades = new ArrayList<>();
            Metrics[] terms = new Metrics[AdapterAuthProvider.GRADE_TERMS_PER_YEAR];
            for (int term = 1; term <= terms.length; term++) {
                terms[term - 1] = append(grades, client.grades(school, session.cookies(), start, term), start, term);
            }
            GradeDocument doc = new GradeDocument();
            doc.setGradeList(atYear(index, grades));
            doc.setFirstTermGPAList(atYear(index, terms[0].gpa()));
            doc.setSecondTermGPAList(atYear(index, terms[1].gpa()));
            doc.setFirstTermIGPList(atYear(index, terms[0].igp()));
            doc.setSecondTermIGPList(atYear(index, terms[1].igp()));
            return doc;
        });
    }

    private static <T> List<T> atYear(int index, T value) {
        List<T> years = new ArrayList<>(Collections.nCopies(index, null));
        years.add(value);
        return years;
    }

    private record Metrics(double gpa, double igp) { }

    private static Metrics append(List<Grade> grades, List<GradeRow> rows, int year, int term) {
        double credits = 0, points = 0;
        for (GradeRow row : rows) {
            Grade grade = new Grade();
            grade.setGradeYear(year + "-" + (year + 1));
            grade.setGradeTerm(String.valueOf(term));
            grade.setGradeName(row.courseName());
            grade.setGradeId(row.courseId());
            grade.setGradeScore(row.score());
            grade.setGradeType(row.courseType());
            grade.setGradeCredit(Objects.toString(row.credit(), null));
            grade.setGradeGpa(Objects.toString(row.gradePoint(), null));
            grades.add(grade);
            if (row.credit() == null || row.gradePoint() == null) continue;
            double nextCredits = credits + row.credit();
            double nextPoints = points + row.credit() * row.gradePoint();
            if (Double.isFinite(nextCredits) && Double.isFinite(nextPoints)) {
                credits = nextCredits;
                points = nextPoints;
            }
        }
        DecimalFormat format = new DecimalFormat("#.00", DecimalFormatSymbols.getInstance(Locale.ROOT));
        return new Metrics(credits == 0 ? 0 : rounded(format, points / credits), rounded(format, points));
    }

    private static double rounded(DecimalFormat format, double value) {
        if (!Double.isFinite(value)) return 0;
        try {
            return Double.parseDouble(format.format(value));
        } catch (NumberFormatException invalid) {
            return 0;
        }
    }

    @Override
    public ScheduleDocument fetchStudentSchedule(String sessionId)
            throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException {
        LocalDate date = LocalDate.now(clock);
        int month = date.getMonthValue();
        int term = month >= 8 || month == 1 ? 1 : 2;
        return auth.read(sessionId, schoolId, (client, school, session) -> {
            List<Schedule> list = new ArrayList<>();
            for (Course course : client.schedule(school, session.cookies(), academicYear(date), term)) {
                append(list, course);
            }
            ScheduleDocument doc = new ScheduleDocument();
            doc.setScheduleList(list);
            return doc;
        });
    }

    private static void append(List<Schedule> list, Course c) {
        if (c == null || c.name() == null || c.name().isBlank() || c.weeks() == null
                || c.weekday() == null || c.weekday() < 1 || c.weekday() > 7
                || c.startSection() == null || c.startSection() < 1 || c.sectionCount() == null || c.sectionCount() < 1) return;
        int row = c.startSection() - 1, column = c.weekday() - 1;
        if (row * 7L + column > Integer.MAX_VALUE) return;
        List<Integer> weeks = c.weeks().stream().filter(w -> w != null && w > 0).distinct().sorted().toList();
        for (int i = 0; i < weeks.size(); ) {
            int first = weeks.get(i++), last = first;
            while (i < weeks.size() && weeks.get(i) == last + 1) last = weeks.get(i++);
            Schedule s = new Schedule();
            s.setScheduleName(c.name());
            s.setScheduleTeacher(c.teacher());
            s.setScheduleLocation(c.location());
            s.setRow(row);
            s.setColumn(column);
            s.setPosition(row * 7 + column);
            s.setColorCode(ScheduleUtils.getScheduleColor(s.getPosition()));
            s.setScheduleLength(c.sectionCount());
            s.setScheduleLesson("第" + c.startSection() + "-" + ((long) row + c.sectionCount()) + "节");
            s.setMinScheduleWeek(first);
            s.setMaxScheduleWeek(last);
            s.setScheduleWeek("第" + first + "周至第" + last + "周");
            list.add(s);
        }
    }
}
