package cn.gdeiassistant.core.campus;

import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.pojo.entity.UserCertificateEntity;
import cn.gdeiassistant.common.spi.campus.AcademicProvider;
import cn.gdeiassistant.common.spi.campus.AcademicProviderContractTest;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.integration.edu.EduSystemClient;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.BeforeEach;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GdeiAcademicProviderTest extends AcademicProviderContractTest {

    private final UserCertificateService certificates = mock(UserCertificateService.class);
    private final EduSystemClient client = mock(EduSystemClient.class);

    @BeforeEach
    void fixture() throws Exception {
        when(certificates.getUserLoginCertificate(sessionId())).thenReturn(new User("owner"));
        when(certificates.getUserSessionCertificate(sessionId())).thenReturn(new UserCertificateEntity());
        when(client.fetchGradeListPage(eq(sessionId()), any())).thenReturn(Jsoup.parse("""
                <select id="ddlXN"><option>2025-2026</option><option>2024-2025</option></select>
                <input name="__VIEWSTATE" value="state">
                """));
        when(client.fetchGradeByYear(eq(sessionId()), any(), eq("state"), eq("2025-2026")))
                .thenReturn(Jsoup.parse("""
                        <table class="datelist"><tr><th>header</th></tr>
                        <tr><td>2025-2026</td><td>1</td><td>id</td><td>Course</td><td>Required</td>
                        <td></td><td>2</td><td>3.5</td><td>90</td></tr></table>
                        """));
        when(client.fetchScheduleDocument(eq(sessionId()), any())).thenReturn(Jsoup.parse("""
                <table id="Table1"><tr></tr><tr></tr><tr><td>Morning</td><td>1</td>
                <td>Course$info$Required$info$周一第1节{第1-16周}$info$Teacher$info$Room</td></tr></table>
                """));
    }

    @Override
    protected AcademicProvider provider() {
        return new GdeiAcademicProvider(certificates, client);
    }

    @Override
    protected String expectedSchoolId() {
        return "gdei";
    }

    @Override
    protected String sessionId() {
        return "student-session";
    }
}
