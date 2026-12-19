package cn.gdeiassistant.core.campus;

import cn.gdeiassistant.common.spi.campus.LegacyCampus;
import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.common.exception.queryexception.NotAvailableConditionException;
import cn.gdeiassistant.common.exception.queryexception.TimeStampIncorrectException;
import cn.gdeiassistant.common.i18n.Messages;
import cn.gdeiassistant.common.pojo.document.GradeDocument;
import cn.gdeiassistant.common.pojo.document.ScheduleDocument;
import cn.gdeiassistant.common.pojo.entity.Grade;
import cn.gdeiassistant.common.pojo.entity.Schedule;
import cn.gdeiassistant.common.pojo.entity.UserCertificateEntity;
import cn.gdeiassistant.common.spi.campus.AcademicProvider;
import cn.gdeiassistant.common.spi.campus.SchoolId;
import cn.gdeiassistant.common.tools.utils.ScheduleUtils;
import cn.gdeiassistant.core.gradequery.pojo.GradeQueryResult;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.integration.edu.EduSystemClient;
import cn.gdeiassistant.integration.edu.pojo.EduSessionCredential;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Component
public class GdeiAcademicProvider implements AcademicProvider {

    private final Logger logger = LoggerFactory.getLogger(GdeiAcademicProvider.class);
    private final UserCertificateService userCertificateService;
    private final EduSystemClient eduSystemClient;

    public GdeiAcademicProvider(UserCertificateService userCertificateService, EduSystemClient eduSystemClient) {
        this.userCertificateService = userCertificateService;
        this.eduSystemClient = eduSystemClient;
    }

    @Override
    public String schoolId() {
        return SchoolId.GDEI;
    }

    @Override
    public boolean usesCache() {
        return true;
    }

    @Override
    public GradeDocument fetchGrades(String sessionId, int year) throws NetWorkTimeoutException,
            PasswordIncorrectException, ServerErrorException, TimeStampIncorrectException, NotAvailableConditionException {
        GradeQueryResult result = fetchGradeYear(sessionId, year);
        int index = result.getYear();
        List<Grade> grades = new ArrayList<>(result.getFirstTermGradeList());
        grades.addAll(result.getSecondTermGradeList());
        GradeDocument document = new GradeDocument();
        document.setGradeList(atYear(index, grades));
        document.setFirstTermGPAList(atYear(index, result.getFirstTermGPA()));
        document.setSecondTermGPAList(atYear(index, result.getSecondTermGPA()));
        document.setFirstTermIGPList(atYear(index, result.getFirstTermIGP()));
        document.setSecondTermIGPList(atYear(index, result.getSecondTermIGP()));
        return document;
    }

    // GDEI returns one year per request. Preserve its index without fetching earlier years.
    private static <T> List<T> atYear(int index, T value) {
        List<T> years = new ArrayList<>(Collections.nCopies(index, null));
        years.add(value);
        return years;
    }

    private GradeQueryResult fetchGradeYear(String sessionId, Integer year) throws NetWorkTimeoutException,
            PasswordIncorrectException, ServerErrorException, TimeStampIncorrectException, NotAvailableConditionException {
        LegacyCampus.checkSession(userCertificateService, sessionId);
        UserCertificateEntity userCertificate = userCertificateService.getUserSessionCertificate(sessionId);
        EduSessionCredential credential = toEduCredential(userCertificate);
        GradeQueryResult GradeQueryResult = new GradeQueryResult();
        try {
            Document listPageDoc = eduSystemClient.fetchGradeListPage(sessionId, credential);
            List<String> yearList = new ArrayList<>();
            Element yearSelect = listPageDoc.getElementById("ddlXN");
            Elements yearOptions = yearSelect.select("option");
            for (Element element : yearOptions) {
                if (!element.text().trim().isEmpty()) {
                    yearList.add(element.text());
                }
            }
            Collections.reverse(yearList);
            if (yearList.isEmpty() || yearList.size() <= year || year < -1) {
                throw new NotAvailableConditionException(Messages.get("grade.currentYearUnavailable"));
            }
            if (year == -1) {
                year = yearList.size() - 1;
            }
            GradeQueryResult.setYear(year);
            String viewState = listPageDoc.select("input[name=__VIEWSTATE]").val();
            String yearOptionValue = yearList.get(year);
            Document gradeDoc = eduSystemClient.fetchGradeByYear(sessionId, credential, viewState, yearOptionValue);
            Element element = gradeDoc.getElementsByClass("datelist").first();
            if (element == null) {
                throw new ServerErrorException(Messages.get("grade.eduSystemError"));
            }
            Elements trs = element.getElementsByTag("tr");
            List<Grade> firstTermGradeList = new ArrayList<>();
            List<Grade> secondTermGradeList = new ArrayList<>();
            double firstTermIGP = 0;
            double secondTermIGP = 0;
            double firstCreditSum = 0;
            double secondCreditSum = 0;
            double firstTermGPA = 0;
            double secondTermGPA = 0;
            for (int i = 1; i < trs.size(); i++) {
                Element e = trs.get(i);
                Elements tds = e.getElementsByTag("td");
                String grade_year = tds.get(0).text();
                String grade_term = tds.get(1).text();
                String grade_id = tds.get(2).text();
                String grade_name = tds.get(3).text();
                String grade_type = tds.get(4).text();
                String grade_credit = tds.get(6).text();
                String grade_gpa = tds.get(7).text();
                String grade_score = tds.get(8).text();
                Grade grade = new Grade();
                grade.setGradeYear(grade_year);
                grade.setGradeTerm(grade_term);
                grade.setGradeId(grade_id);
                grade.setGradeName(grade_name);
                grade.setGradeType(grade_type);
                grade.setGradeCredit(grade_credit);
                grade.setGradeGpa(grade_gpa);
                grade.setGradeScore(grade_score);
                if (grade_term.equals("1")) {
                    firstTermIGP = firstTermIGP + (Double.parseDouble(grade_credit) * Double.parseDouble(grade_gpa));
                    firstCreditSum = firstCreditSum + Double.parseDouble(grade_credit);
                    firstTermGradeList.add(grade);
                } else if (grade_term.equals("2")) {
                    secondTermIGP = secondTermIGP + (Double.parseDouble(grade_credit) * Double.parseDouble(grade_gpa));
                    secondCreditSum = secondCreditSum + Double.parseDouble(grade_credit);
                    secondTermGradeList.add(grade);
                }
            }
            if (firstCreditSum != 0) {
                firstTermGPA = firstTermIGP / firstCreditSum;
            }
            if (secondCreditSum != 0) {
                secondTermGPA = secondTermIGP / secondCreditSum;
            }
            DecimalFormat decimalFormat = new DecimalFormat("#.00", java.text.DecimalFormatSymbols.getInstance(java.util.Locale.ROOT));
            firstTermIGP = Double.parseDouble(decimalFormat.format(firstTermIGP));
            secondTermIGP = Double.parseDouble(decimalFormat.format(secondTermIGP));
            firstTermGPA = Double.parseDouble(decimalFormat.format(firstTermGPA));
            secondTermGPA = Double.parseDouble(decimalFormat.format(secondTermGPA));
            GradeQueryResult.setFirstTermIGP(firstTermIGP);
            GradeQueryResult.setFirstTermGPA(firstTermGPA);
            GradeQueryResult.setSecondTermIGP(secondTermIGP);
            GradeQueryResult.setSecondTermGPA(secondTermGPA);
            GradeQueryResult.setFirstTermGradeList(firstTermGradeList);
            GradeQueryResult.setSecondTermGradeList(secondTermGradeList);
            return GradeQueryResult;
        } catch (PasswordIncorrectException ignored) {
            throw new PasswordIncorrectException(Messages.get("grade.userPasswordIncorrect"));
        } catch (TimeStampIncorrectException e) {
            logger.error("课程成绩查询异常：", e);
            throw new TimeStampIncorrectException(Messages.get("gradequery.timestampInvalid"));
        } catch (NotAvailableConditionException e) {
            logger.error("课程成绩查询异常：", e);
            throw new NotAvailableConditionException(Messages.get("query.conditionUnavailable"));
        } catch (ServerErrorException e) {
            logger.error("课程成绩查询异常：", e);
            throw new ServerErrorException(Messages.get("grade.eduSystemError"));
        } catch (java.io.IOException e) {
            logger.error("课程成绩查询异常：", e);
            throw new NetWorkTimeoutException(Messages.get("grade.networkTimeout"));
        } catch (Exception e) {
            logger.error("课程成绩查询异常：", e);
            throw new ServerErrorException(Messages.get("grade.eduSystemError"));
        }
    }

    @Override
    public ScheduleDocument fetchStudentSchedule(String sessionId) throws NetWorkTimeoutException,
            PasswordIncorrectException, ServerErrorException, TimeStampIncorrectException {
        ScheduleDocument scheduleDocument = new ScheduleDocument();
        LegacyCampus.checkSession(userCertificateService, sessionId);
        UserCertificateEntity userCertificate = userCertificateService.getUserSessionCertificate(sessionId);
        EduSessionCredential credential = toEduCredential(userCertificate);
        try {
            Document document = eduSystemClient.fetchScheduleDocument(sessionId, credential);
            Element table = document.getElementById("Table1");
                            Elements trs = table.select("tr");
                            // The sentinel marks slots occupied by a course spanning multiple rows.
                            Schedule specialEmptySchedule = new Schedule();
                            Schedule[][] schedulesWithSpecialEmptySchedule = new Schedule[70][10];
                            List<Schedule> schedulesWithoutSpecialEmptySchedule = new ArrayList<>();
                            int currentPosition = 0;
                            int currentRowMaxPosition = 0;
                            for (int row = 2; row < trs.size(); row++) {
                                Elements tds = trs.get(row).select("td");
                                // Rows beginning a time block have an extra label column.
                                int currentColumnIndexInThisRow;
                                if (row == 2 || row == 6 || row == 10) {
                                    currentColumnIndexInThisRow = 2;
                                } else {
                                    currentColumnIndexInThisRow = 1;
                                }
                                int maxColumnIndex;
                                if (tds.size() < 7) {
                                    maxColumnIndex = tds.size() - 1;
                                } else {
                                    maxColumnIndex = 6;
                                }
                                for (currentRowMaxPosition = currentRowMaxPosition + 7; currentPosition < currentRowMaxPosition && currentPosition < schedulesWithSpecialEmptySchedule.length; currentPosition++) {
                                    if (schedulesWithSpecialEmptySchedule[currentPosition][0] == specialEmptySchedule) {
                                    } else {
                                        if (currentPosition % 7 <= maxColumnIndex && currentColumnIndexInThisRow < tds.size()) {
                                            // An empty cell contains a non-breaking space.
                                            if (tds.get(currentColumnIndexInThisRow).text().equals(" ")) {
                                            } else {
                                                int rowspan;
                                                if (tds.get(currentColumnIndexInThisRow).hasAttr("rowspan")) {
                                                    rowspan = Integer.parseInt(tds.get(currentColumnIndexInThisRow).attr("rowspan"));
                                                    if (rowspan < 1 || rowspan > 4) throw new ServerErrorException(Messages.get("schedulequery.courseLengthInvalid"));
                                                    for (int offset = 1; offset < rowspan; offset++) {
                                                        int covered = currentPosition + offset * 7;
                                                        if (covered >= schedulesWithSpecialEmptySchedule.length) throw new ServerErrorException(Messages.get("schedulequery.courseOutOfRange"));
                                                        schedulesWithSpecialEmptySchedule[covered][0] = specialEmptySchedule;
                                                    }
                                                } else {
                                                    rowspan = 1;
                                                }
                                                String[] string = tds.get(currentColumnIndexInThisRow).text().split("\\$info\\$");
                                                int n = 0;
                                                if (string.length == 0) {
                                                    schedulesWithSpecialEmptySchedule[currentPosition][0] = specialEmptySchedule;
                                                } else {
                                                    for (int j = 0; j < string.length; j++) {
                                                        if (string[j].isEmpty() || string[j].charAt(0) == '<' || string[j].equals(" ") || string[j].charAt(0) == '(') {
                                                            // Skip fragments that cannot start a course entry.
                                                        } else {
                                                            if (j > string.length - 4) throw new ServerErrorException(Messages.get("schedulequery.courseInfoIncomplete"));
                                                            String[] time = string[j + 2].split("[{]");
                                                            String week = null;
                                                            if (time.length < 2) {
                                                                week = time[0].substring(0, time[0].length() - 1);
                                                            } else {
                                                                week = time[1].substring(0, time[1].length() - 1);
                                                            }
                                                            String name = string[j];
                                                            String lesson = time[0];
                                                            String type = string[j + 1];
                                                            String teacher = string[j + 3];
                                                            String location = "";
                                                            if (string.length <= j + 4 || string[j + 4] == null) {
                                                                location = "暂未安排";
                                                            } else {
                                                                if (string[j + 4].contains("（")) {
                                                                    String[] locations = string[j + 4].split("（");
                                                                    location = locations[0];
                                                                } else {
                                                                    location = string[j + 4];
                                                                }
                                                            }
                                                            Schedule schedule = new Schedule();
                                                            schedule.setPosition(currentPosition);
                                                            schedule.setScheduleLength(rowspan);
                                                            schedule.setScheduleName(name);
                                                            schedule.setScheduleType(type);
                                                            schedule.setScheduleLesson(lesson);
                                                            String[] weekString = week.split("-");
                                                            int minWeekNumber;
                                                            int maxWeekNumber;
                                                            if (weekString[1].contains("|")) {
                                                                String[] s1 = weekString[1].split("\\|");
                                                                minWeekNumber = Integer.valueOf(weekString[0].substring(1));
                                                                maxWeekNumber = Integer.valueOf(s1[0].substring(0, s1[0].length() - 1));
                                                            } else {
                                                                minWeekNumber = Integer.valueOf(weekString[0].substring(1));
                                                                maxWeekNumber = Integer.valueOf(weekString[1].substring(0, weekString[1].length() - 1));
                                                            }
                                                            schedule.setMinScheduleWeek(minWeekNumber);
                                                            schedule.setMaxScheduleWeek(maxWeekNumber);
                                                            schedule.setScheduleWeek("第" + minWeekNumber + "周至第" + maxWeekNumber + "周");
                                                            schedule.setScheduleTeacher(teacher);
                                                            schedule.setScheduleLocation(location);
                                                            schedule.setRow(row - 2);
                                                            if (row == 2 || row == 6 || row == 10) {
                                                                schedule.setColumn(currentColumnIndexInThisRow - 2);
                                                            } else {
                                                                schedule.setColumn(currentColumnIndexInThisRow - 1);
                                                            }
                                                            schedule.setColorCode(ScheduleUtils.getScheduleColor(currentPosition));
                                                            if (n >= schedulesWithSpecialEmptySchedule[currentPosition].length) throw new ServerErrorException(Messages.get("schedulequery.tooManyCoursesInSlot"));
                                                            schedulesWithSpecialEmptySchedule[currentPosition][n] = schedule;
                                                            n++;
                                                            j = j + 4;
                                                        }
                                                    }
                                                }
                                            }
                                            currentColumnIndexInThisRow = currentColumnIndexInThisRow + 1;
                                        }
                                    }
                                }
                            }
                            for (Schedule[] schedules : schedulesWithSpecialEmptySchedule) {
                                for (Schedule schedule : schedules) {
                                    if (schedule != null && schedule != specialEmptySchedule) {
                                        schedulesWithoutSpecialEmptySchedule.add(schedule);
                                    }
                                }
                            }
                            scheduleDocument.setScheduleList(schedulesWithoutSpecialEmptySchedule);
        } catch (ServerErrorException e) {
            logger.error("查询课表异常：", e);
            throw new ServerErrorException(Messages.get("grade.eduSystemError"));
        } catch (PasswordIncorrectException ignored) {
            throw new PasswordIncorrectException(Messages.get("grade.userPasswordIncorrect"));
        } catch (TimeStampIncorrectException e) {
            logger.error("查询课表异常；", e);
            throw new TimeStampIncorrectException(Messages.get("gradequery.timestampInvalid"));
        } catch (IOException e) {
            logger.error("查询课表异常：", e);
            throw new NetWorkTimeoutException(Messages.get("grade.networkTimeout"));
        } catch (Exception e) {
            logger.error("查询课表异常：", e);
            throw new ServerErrorException(Messages.get("grade.eduSystemError"));
        }
        return scheduleDocument;
    }

    private static EduSessionCredential toEduCredential(UserCertificateEntity entity) {
        EduSessionCredential cred = new EduSessionCredential();
        cred.setUsername(entity.getUser() != null ? entity.getUser().getUsername() : null);
        cred.setNumber(entity.getNumber());
        cred.setKeycode(entity.getKeycode());
        cred.setTimestamp(entity.getTimestamp());
        return cred;
    }
}
