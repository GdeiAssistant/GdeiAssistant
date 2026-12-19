package cn.gdeiassistant.core.campus;

import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.pojo.entity.UserCertificateEntity;
import cn.gdeiassistant.common.spi.campus.CardProvider;
import cn.gdeiassistant.common.spi.campus.CardProviderContractTest;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.integration.card.CardClient;
import cn.gdeiassistant.integration.httpclient.HttpClientSession;
import cn.gdeiassistant.integration.httpclient.HttpClientUtils;
import org.apache.http.client.CookieStore;
import org.apache.http.impl.client.CloseableHttpClient;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GdeiCardProviderTest extends CardProviderContractTest {

    private final UserCertificateService certificates = mock(UserCertificateService.class);
    private final HttpClientUtils clients = mock(HttpClientUtils.class);
    private final CardClient client = mock(CardClient.class);

    @BeforeEach
    void fixture() throws Exception {
        var certificate = new UserCertificateEntity();
        certificate.setUser(new User("student"));
        when(certificates.getUserLoginCertificate(sessionId())).thenReturn(certificate.getUser());
        when(certificates.getUserSessionCertificate(sessionId())).thenReturn(certificate);
        when(clients.getHttpClient(sessionId(), true, 15))
                .thenReturn(new HttpClientSession(mock(CloseableHttpClient.class), mock(CookieStore.class)));
        when(client.fetchCardBasicInfoDocument(sessionId())).thenReturn(Jsoup.parse("""
                <div class="Jbinfo"><em>Student</em><em>student-number</em></div>
                <div class="Jbinfo"><em>card number</em><em>18.00</em></div>
                <div class="Jbinfo"><em>0.00</em></div>
                <div class="careful"><em>正常</em><em>未冻结</em></div>
                """));
        when(client.fetchCardTrjnListByDateDocument(sessionId(), 2024, 2, 29, 1)).thenReturn(Jsoup.parse("""
                <table class="table_show"><tr><th>header</th></tr><tr><td>a b c d total:1</td></tr>
                <tr><td>12:00</td><td>Shop</td><td></td><td>Payment</td><td>2.50</td><td>18.00</td></tr>
                </table>
                """));
    }

    @Override
    protected CardProvider provider() {
        return new GdeiCardProvider(clients, certificates, client);
    }

    @Override
    protected String expectedSchoolId() {
        return "gdei";
    }

    @Override
    protected String sessionId() {
        return "student-session";
    }

    @Test
    void calendarValidationIsLeftToTheSchool() throws Exception {
        when(client.fetchCardTrjnListByDateDocument(sessionId(), 2023, 2, 29, 1)).thenReturn(Jsoup.parse("""
                <table class="table_show"><tr><th>header</th></tr><tr><td>当前查询条件内没有流水记录</td></tr></table>
                """));
        assertThat(provider().fetchTransactions(sessionId(), 2023, 2, 29).cardList()).isEmpty();
    }
}
