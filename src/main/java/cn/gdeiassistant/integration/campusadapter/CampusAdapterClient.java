package cn.gdeiassistant.integration.campusadapter;

import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public interface CampusAdapterClient {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record School(@JsonIgnore String id, String host, int port, boolean ssl,
                  @JsonProperty("captcha_type") String captchaType,
                  @JsonProperty("login_url_path") String loginUrlPath,
                  @JsonProperty("path_prefix") String pathPrefix,
                  @JsonProperty("login_variant") String loginVariant) {
        public School(String id, String host, int port, boolean ssl, String captchaType, String loginUrlPath,
                      String pathPrefix) {
            this(id, host, port, ssl, captchaType, loginUrlPath, pathPrefix, null);
        }
    }

    record Session(String canonicalUsername, String cookies, Integer cohortYear) {
        @Override public String toString() { return "Session[redacted]"; }
    }

    record GradeRow(String courseId, String courseName, Double credit, String score, Double gradePoint,
                    String courseType, Integer term) {
        public GradeRow {
            if (credit != null && !Double.isFinite(credit)) credit = null;
            if (gradePoint != null && !Double.isFinite(gradePoint)) gradePoint = null;
        }
    }

    record Course(String name, String teacher, String location, Integer weekday, Integer startSection,
                  Integer sectionCount, List<Integer> weeks) { }

    enum ProbeResult {
        OK, CAPTCHA, NO_FORM, HTTP_STATUS, REDIRECT_LIMIT, INVALID_PAGE, SCHOOL_NOT_ALLOWED,
        UPSTREAM_UNAVAILABLE, INFRASTRUCTURE
    }

    ProbeResult probe(School school);

    final class UpstreamUnavailable extends NetWorkTimeoutException {
        public UpstreamUnavailable() { super("userlogin.campusAuthTimeout", null, null); }
    }

    final class UpstreamChanged extends ServerErrorException {
        public UpstreamChanged() { super("userlogin.campusAuthUnavailable", null, null); }
    }

    final class SessionExpired extends ServerErrorException { }

    Session login(School school, String username, String password)
            throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException;

    List<GradeRow> grades(School school, String cookies, int year, int term)
            throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException;

    List<Course> schedule(School school, String cookies, int year, int term)
            throws NetWorkTimeoutException, PasswordIncorrectException, ServerErrorException;
}
