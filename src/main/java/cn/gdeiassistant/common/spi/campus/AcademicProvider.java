package cn.gdeiassistant.common.spi.campus;

import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.common.exception.queryexception.NotAvailableConditionException;
import cn.gdeiassistant.common.exception.queryexception.TimeStampIncorrectException;
import cn.gdeiassistant.common.pojo.document.GradeDocument;
import cn.gdeiassistant.common.pojo.document.ScheduleDocument;

/** Student academic data for a logged-in session at one school. */
public interface AcademicProvider {

    String schoolId();

    boolean usesCache();

    /**
     * Year is zero-based, with -1 selecting the latest year (last index).
     * Only the requested index needs to be populated across the five parallel lists.
     * An unavailable year may be outside the document or rejected by the school.
     */
    GradeDocument fetchGrades(String sessionId, int year) throws NetWorkTimeoutException,
            PasswordIncorrectException, ServerErrorException, TimeStampIncorrectException, NotAvailableConditionException;

    /** All weeks, before merging the user's custom courses. */
    ScheduleDocument fetchStudentSchedule(String sessionId) throws NetWorkTimeoutException,
            PasswordIncorrectException, ServerErrorException, TimeStampIncorrectException;
}
