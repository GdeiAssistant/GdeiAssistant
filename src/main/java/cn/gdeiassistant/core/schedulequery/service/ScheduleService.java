package cn.gdeiassistant.core.schedulequery.service;

import cn.gdeiassistant.common.spi.campus.LegacyCampus;
import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.common.exception.customscheduleexception.CountOverLimitException;
import cn.gdeiassistant.common.exception.customscheduleexception.GenerateScheduleException;
import cn.gdeiassistant.common.exception.databaseexception.DataNotExistException;
import cn.gdeiassistant.common.exception.queryexception.NotAvailableConditionException;
import cn.gdeiassistant.common.exception.queryexception.TimeStampIncorrectException;
import cn.gdeiassistant.common.exception.recognitionexception.RecognitionException;
import cn.gdeiassistant.common.pojo.document.CustomScheduleDocument;
import cn.gdeiassistant.common.pojo.document.ScheduleDocument;
import cn.gdeiassistant.common.pojo.entity.CustomSchedule;
import cn.gdeiassistant.common.pojo.entity.Schedule;
import cn.gdeiassistant.common.pojo.entity.TeacherSchedule;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.spi.campus.AcademicProvider;
import cn.gdeiassistant.common.spi.campus.AcademicProviderRegistry;
import cn.gdeiassistant.core.schedulequery.pojo.ScheduleQueryResult;
import cn.gdeiassistant.core.schedule.repository.ScheduleDao;
import cn.gdeiassistant.core.userlogin.service.TeacherLoginService;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.integration.edu.EduSystemClient;
import cn.gdeiassistant.common.tools.utils.ScheduleUtils;
import cn.gdeiassistant.common.tools.utils.WeekUtils;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import cn.gdeiassistant.common.i18n.Messages;

@Service
public class ScheduleService {

    private final Logger logger = LoggerFactory.getLogger(ScheduleService.class);

    private final TeacherLoginService teacherLoginService;

    private final UserCertificateService userCertificateService;

    private final ScheduleDao scheduleDao;

    private final EduSystemClient eduSystemClient;

    private final AcademicProviderRegistry providers;

    public ScheduleService(TeacherLoginService teacherLoginService, UserCertificateService userCertificateService,
                           ScheduleDao scheduleDao, EduSystemClient eduSystemClient, AcademicProviderRegistry providers) {
        this.providers = providers;
        this.teacherLoginService = teacherLoginService;
        this.userCertificateService = userCertificateService;
        this.scheduleDao = scheduleDao;
        this.eduSystemClient = eduSystemClient;
    }

    /**
     * 获取自定义课表信息
     */
    public CustomScheduleDocument getCustomSchedule(String sessionId) {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        return scheduleDao.queryCustomSchedule(user.getUsername());
    }

    /**
     * 添加自定义课程信息
     *
     * @param sessionId
     * @param customSchedule
     * @throws GenerateScheduleException
     * @throws CountOverLimitException
     */
    public void addCustomSchedule(String sessionId, CustomSchedule customSchedule)
            throws GenerateScheduleException, CountOverLimitException, NotAvailableConditionException {
        ScheduleUtils.generateCustomSchedule(customSchedule);
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        CustomScheduleDocument doc = getCustomSchedule(sessionId);
        if (doc != null && doc.getScheduleMap() != null) {
            int newRow = customSchedule.getPosition() / 7;
            int newCol = customSchedule.getPosition() % 7;
            int newLen = customSchedule.getScheduleLength() != null ? customSchedule.getScheduleLength() : 1;
            long newRowEnd = (long) newRow + newLen - 1;
            int minWeek = customSchedule.getMinScheduleWeek() != null ? customSchedule.getMinScheduleWeek() : 1;
            int maxWeek = customSchedule.getMaxScheduleWeek() != null ? customSchedule.getMaxScheduleWeek() : 20;
            for (Schedule s : doc.getScheduleMap().values()) {
                if (s.getPosition() == null) continue;
                int exCol = s.getPosition() % 7;
                if (newCol != exCol) continue;
                int exRow = s.getRow() != null ? s.getRow() : (s.getPosition() / 7);
                int exLen = s.getScheduleLength() != null ? s.getScheduleLength() : 1;
                long exRowEnd = (long) exRow + exLen - 1;
                if (newRowEnd < exRow || exRowEnd < newRow) continue;
                Integer exMin = s.getMinScheduleWeek();
                Integer exMax = s.getMaxScheduleWeek();
                if (exMin == null) exMin = 1;
                if (exMax == null) exMax = 20;
                if (minWeek <= exMax && maxWeek >= exMin) {
                    throw new NotAvailableConditionException(Messages.get("schedulequery.timeSlotOccupied"));
                }
            }
        }
        scheduleDao.addCustomSchedule(user.getUsername(), customSchedule);
    }

    /**
     * 删除自定义课程信息（按 position 定位，CustomSchedule 无 id 字段）。
     * 校验该 position 必须属于当前 sessionId 对应用户的 custom_schedule，否则视为越权。
     *
     * @param sessionId 当前会话
     * @param position  自定义课程 position
     * @throws cn.gdeiassistant.common.exception.databaseexception.DataNotExistException 当该 position 非当前用户自定义课程时
     */
    public void deleteCustomSchedule(String sessionId, Integer position) throws DataNotExistException {
        deleteCustomSchedule(sessionId, position, null);
    }

    public void deleteCustomSchedule(String sessionId, Integer position, String courseId) throws DataNotExistException {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        boolean removed = courseId == null ? scheduleDao.deleteCustomSchedule(user.getUsername(), position)
                : scheduleDao.deleteCustomSchedule(user.getUsername(), position, courseId);
        if (!removed) {
            throw new DataNotExistException(Messages.get("schedulequery.illegalOperation"));
        }
    }

    /**
     * 清空缓存的课表信息
     *
     * @param sessionId
     */
    public void clearSchedule(String sessionId) {
        User user = userCertificateService.getUserLoginCertificate(sessionId);
        scheduleDao.removeSchedule(user.getUsername());
    }

    /**
     * 查询课表
     *
     * @param sessionId
     * @param queryWeek
     * @return
     * @throws Exception
     */
    public ScheduleQueryResult querySchedule(String sessionId, Integer queryWeek) throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException, TimeStampIncorrectException {
        ScheduleQueryResult ScheduleQueryResult = new ScheduleQueryResult();
        String username = LegacyCampus.academicUser(userCertificateService, sessionId,
                userCertificateService::academicEnabled).getUsername();
        AcademicProvider provider = providers.forEligibleUser(username);
        ScheduleDocument scheduleDocument = provider.usesCache() ? scheduleDao.querySchedule(username) : null;
        if (scheduleDocument == null) {
            scheduleDocument = provider.fetchStudentSchedule(sessionId);
        }
        List<Schedule> cachedList = scheduleDocument.getScheduleList();
        if (cachedList == null) {
            cachedList = new ArrayList<>();
            scheduleDocument.setScheduleList(cachedList);
        }
        ScheduleQueryResult.setScheduleList(new ArrayList<>(cachedList));
        // Only custom courses get the flag that enables deletion in the UI.
        CustomScheduleDocument customScheduleDocument = username.contains(":")
                ? scheduleDao.queryCustomSchedule(username) : getCustomSchedule(sessionId);
        if (customScheduleDocument != null && customScheduleDocument.getScheduleMap() != null) {
            List<Schedule> mainList = ScheduleQueryResult.getScheduleList();
            if (mainList != null) {
                for (Schedule schedule : customScheduleDocument.getScheduleMap().values()) {
                    schedule.setIsCustom(true);
                    mainList.add(schedule);
                }
            }
        }
        if (queryWeek == null && username.contains(":")) queryWeek = 0;
        if (queryWeek == null) {
            ScheduleQueryResult.setScheduleList(ScheduleUtils.getSpecifiedWeekSchedule
                    (ScheduleQueryResult.getScheduleList(), WeekUtils.getCurrentWeek()));
            ScheduleQueryResult.setWeek(WeekUtils.getCurrentWeek());
        } else if (queryWeek.equals(0)) {
            // Week zero requests the full schedule.
            ScheduleQueryResult.setScheduleList(ScheduleQueryResult.getScheduleList());
            ScheduleQueryResult.setWeek(0);
        } else {
            ScheduleQueryResult.setScheduleList(ScheduleUtils.getSpecifiedWeekSchedule
                    (ScheduleQueryResult.getScheduleList(), queryWeek));
            ScheduleQueryResult.setWeek(queryWeek);
        }
        return ScheduleQueryResult;
    }

    /**
     * 强制更新当前用户的课表缓存（清空 MongoDB 缓存并实时从教务系统拉取一次）
     * 清空 MongoDB 缓存并实时从教务系统拉取一次。
     *
     * @param sessionId
     */
    public void updateScheduleCache(String sessionId) throws Exception {
        String username = LegacyCampus.academicUser(userCertificateService, sessionId,
                userCertificateService::academicEnabled).getUsername();
        if (!providers.forEligibleUser(username).usesCache()) return;
        scheduleDao.removeSchedule(username);
        // Refresh the current week immediately for the next read.
        querySchedule(sessionId, null);
    }

    /**
     * 查询教师个人课表
     *
     * @param sessionId
     * @param username
     * @param password
     * @param year
     * @param term
     * @param teacherName
     * @return
     */
    @Deprecated
    public List<TeacherSchedule> teacherScheduleQuery(String sessionId
            , String username, String password, String year, String term, String teacherName) throws NetWorkTimeoutException, ServerErrorException, PasswordIncorrectException, RecognitionException {
        LegacyCampus.checkSession(userCertificateService, sessionId);
        Document document;
        try {
            document = eduSystemClient.fetchTeacherScheduleDocument(sessionId, username, teacherName, year, term);
        } catch (ServerErrorException e) {
            if (e.getMessage() != null && e.getMessage().contains("需要重新登录")) {
                teacherLoginService.teacherLogin(sessionId, username, password);
                try {
                    document = eduSystemClient.fetchTeacherScheduleDocument(sessionId, username, teacherName, year, term);
                } catch (IOException ex) {
                    logger.error("教师个人课表查询异常：", ex);
                    throw new NetWorkTimeoutException(Messages.get("grade.networkTimeout"));
                }
            } else {
                throw e;
            }
        } catch (IOException e) {
            logger.error("教师个人课表查询异常：", e);
            throw new NetWorkTimeoutException(Messages.get("grade.networkTimeout"));
        }
        Element table = document.getElementById("Table6");
        Elements trs = table.select("tr");
        TeacherSchedule specialEmptySchedule = new TeacherSchedule();
        TeacherSchedule[] schedulesWithSpecialEmptySchedule = new TeacherSchedule[84];
        List<TeacherSchedule> schedulesWithoutSpecialEmptySchedule = new ArrayList<>();
        int currentPosition = 0;
        int currentRowMaxPosition = 0;
        for (int row = 2; row < trs.size(); row++) {
                                Elements tds = trs.get(row).select("td");
                                // Rows beginning a time block have an extra label column.
                                int currentColumnIndexInThisRow;
                                if (row == 2 || row == 7 || row == 11) {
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
                                    if (schedulesWithSpecialEmptySchedule[currentPosition] == specialEmptySchedule) {
                                        // A course in an earlier row spans this slot.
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
                                                        schedulesWithSpecialEmptySchedule[covered] = specialEmptySchedule;
                                                    }
                                                } else {
                                                    rowspan = 1;
                                                }
                                                String[] string = tds.get(currentColumnIndexInThisRow).text().split(" ");
                                                for (int j = 0; j < string.length; j++) {
                                                    if (string[j].isEmpty() || string[j].charAt(0) == '<' || string[j].equals(" ") || string[j].charAt(0) == '(') {
                                                        // Skip fragments that cannot start a course entry.
                                                    } else {
                                                        if (j > string.length - 6) throw new ServerErrorException(Messages.get("schedulequery.teacherCourseInfoIncomplete"));
                                                        String scheduleName = string[j];
                                                        String scheduleType = string[j + 1];
                                                        String scheduleTime = string[j + 2];
                                                        String[] timeParts = scheduleTime.split("\\(", 2);
                                                        if (timeParts.length < 2 || !timeParts[1].contains(")")) throw new ServerErrorException(Messages.get("schedulequery.teacherTimeFormatInvalid"));
                                                        String scheduleWeek = timeParts[0];
                                                        String scheduleLesson = timeParts[1].split("\\)")[0];
                                                        String scheduleLocation = string[j + 4];
                                                        String scheduleClass = string[j + 5];
                                                        TeacherSchedule teacherSchedule = new TeacherSchedule();
                                                        teacherSchedule.setPosition(currentPosition);
                                                        teacherSchedule.setScheduleLength(rowspan);
                                                        teacherSchedule.setScheduleName(scheduleName);
                                                        teacherSchedule.setScheduleType(scheduleType);
                                                        teacherSchedule.setScheduleLesson(scheduleLesson);
                                                        teacherSchedule.setScheduleWeek(scheduleWeek);
                                                        teacherSchedule.setScheduleClass(scheduleClass);
                                                        teacherSchedule.setScheduleLocation(scheduleLocation);
                                                        teacherSchedule.setRow(row - 2);
                                                        teacherSchedule.setColumn(currentPosition % 7);
                                                        teacherSchedule.setColorCode(ScheduleUtils.getScheduleColor(currentPosition));
                                                        schedulesWithSpecialEmptySchedule[currentPosition] = teacherSchedule;
                                                        j = j + 5;
                                                    }
                                                }
                                            }
                                            currentColumnIndexInThisRow = currentColumnIndexInThisRow + 1;
                                        }
                                    }
                                }
                            }
        for (TeacherSchedule teacherSchedule : schedulesWithSpecialEmptySchedule) {
            if (teacherSchedule != null && teacherSchedule != specialEmptySchedule) {
                schedulesWithoutSpecialEmptySchedule.add(teacherSchedule);
            }
        }
        return schedulesWithoutSpecialEmptySchedule;
    }
}
