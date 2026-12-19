package cn.gdeiassistant.core.campus;

import cn.gdeiassistant.common.exception.commonexception.FeatureNotEnabledException;
import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.PasswordIncorrectException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.common.exceptionhandler.GlobalRestExceptionHandler;
import cn.gdeiassistant.common.filter.JwtSessionIdFilter;
import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.pojo.entity.UserCertificateEntity;
import cn.gdeiassistant.common.redis.usercertificate.UserCertificateDao;
import cn.gdeiassistant.common.spi.CacheAllowUserProvider;
import cn.gdeiassistant.common.spi.campus.AcademicProvider;
import cn.gdeiassistant.common.spi.campus.AcademicProviderRegistry;
import cn.gdeiassistant.common.spi.campus.CardProvider;
import cn.gdeiassistant.common.spi.campus.CardProviderRegistry;
import cn.gdeiassistant.common.tools.utils.JwtUtil;
import cn.gdeiassistant.core.bookquery.service.BookQueryService;
import cn.gdeiassistant.core.campuscredential.service.CampusCredentialService;
import cn.gdeiassistant.core.cardquery.pojo.CardQuery;
import cn.gdeiassistant.core.cardquery.service.CardQueryService;
import cn.gdeiassistant.core.cetquery.service.CetQueryService;
import cn.gdeiassistant.core.charge.pojo.dto.ChargeRequestDTO;
import cn.gdeiassistant.core.charge.pojo.entity.ChargeOrderEntity;
import cn.gdeiassistant.core.charge.service.ChargeOrderService;
import cn.gdeiassistant.core.charge.service.ChargeService;
import cn.gdeiassistant.core.chargerequest.controller.ChargeRequestController;
import cn.gdeiassistant.core.collectionquery.service.CollectionQueryService;
import cn.gdeiassistant.core.deletion.service.AccountDeletionService;
import cn.gdeiassistant.core.evaluate.service.EvaluateService;
import cn.gdeiassistant.core.grade.repository.GradeDao;
import cn.gdeiassistant.core.gradequery.service.GradeCronService;
import cn.gdeiassistant.core.gradequery.service.GradeService;
import cn.gdeiassistant.core.graduateexam.service.GraduateExamService;
import cn.gdeiassistant.core.library.controller.LibraryController;
import cn.gdeiassistant.core.schedule.repository.ScheduleDao;
import cn.gdeiassistant.core.schedulequery.service.ScheduleCronService;
import cn.gdeiassistant.core.schedulequery.service.ScheduleService;
import cn.gdeiassistant.core.spareroom.service.SpareRoomService;
import cn.gdeiassistant.core.userlogin.service.GdeiCasAuthProvider;
import cn.gdeiassistant.core.userlogin.service.TeacherLoginService;
import cn.gdeiassistant.core.userlogin.service.UserCertificateService;
import cn.gdeiassistant.core.userlogin.service.UserLoginService;
import cn.gdeiassistant.integration.card.CardClient;
import cn.gdeiassistant.integration.chsi.ChsiClient;
import cn.gdeiassistant.integration.edu.EduSystemClient;
import cn.gdeiassistant.integration.httpclient.HttpClientSession;
import cn.gdeiassistant.integration.httpclient.HttpClientUtils;
import cn.gdeiassistant.integration.library.LibraryClient;
import cn.gdeiassistant.integration.library.pojo.LibraryRenewResult;
import com.auth0.jwt.interfaces.Claim;
import org.apache.http.client.methods.HttpUriRequest;
import org.apache.http.impl.client.BasicCookieStore;
import org.apache.http.impl.client.CloseableHttpClient;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Semaphore;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LegacyCampusTest {
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final UserCertificateService sessions = mock(UserCertificateService.class);
    private final AcademicProviderRegistry academic = mock(AcademicProviderRegistry.class);
    private final CardProviderRegistry cards = mock(CardProviderRegistry.class);
    private final EduSystemClient edu = mock(EduSystemClient.class);
    private final CardClient card = mock(CardClient.class);
    private final LibraryClient library = mock(LibraryClient.class);
    private final ChsiClient chsi = mock(ChsiClient.class);
    private final HttpClientUtils http = mock(HttpClientUtils.class);

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    private void filtered(String principal) throws Exception {
        request.addHeader("Authorization", "Bearer synthetic");
        var jwt = mock(JwtUtil.class);
        var claim = mock(Claim.class);
        when(claim.asString()).thenReturn("s");
        when(jwt.verifyAndParse("synthetic")).thenReturn(Map.of("sessionId", claim));
        var owner = new User(principal);
        when(sessions.getUserLoginCertificate("s")).thenReturn(owner);
        when(sessions.isAccountActive(principal)).thenReturn(true);
        new JwtSessionIdFilter(jwt, sessions).doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            assertSame(owner, req.getAttribute("user"));
            assertEquals("s", req.getAttribute("sessionId"));
            doReturn(null).when(sessions).getUserLoginCertificate("s");
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        });
    }

    private void denied(Executable... calls) throws Exception {
        when(sessions.getUserLoginCertificate("s")).thenReturn(new User("west:Student01"));
        for (var call : calls) assertThrows(FeatureNotEnabledException.class, call);
        filtered("west:Student01");
        for (var call : calls) assertThrows(FeatureNotEnabledException.class, call);
        verifyNoInteractions(academic, cards, http, edu, card, library, chsi);
        verify(sessions, never()).getUserSessionCertificate(any());
        verify(sessions, never()).verifyCurrentPassword(any(), any());
        verify(sessions, never()).syncUpdateSessionCertificate(any(), any(), any());
    }

    @Test
    void rejectsBeforeAcademicRoutingRefreshOrTeacherLogin() throws Exception {
        var teacher = new TeacherLoginService(null, http, null, sessions);
        var grades = new GradeService(sessions, null, academic);
        var schedules = new ScheduleService(teacher, sessions, null, edu, academic);
        var provider = new GdeiAcademicProvider(sessions, edu);
        denied(() -> grades.queryGrade("s", null), () -> grades.updateGradeCache("s"),
                () -> schedules.querySchedule("s", 1), () -> schedules.updateScheduleCache("s"),
                () -> provider.fetchGrades("s", 0), () -> provider.fetchStudentSchedule("s"),
                () -> schedules.teacherScheduleQuery("s", "teacher", "p", "2026", "1", "name"),
                () -> teacher.teacherLogin("s", "teacher", "p"),
                () -> new EvaluateService(sessions, edu).teacherEvaluate("s", true),
                () -> new SpareRoomService(sessions, edu).querySpareRoom("s", null));
    }

    @Test
    void rejectsBeforeCardRoutingLossOrPayment() throws Exception {
        var service = new CardQueryService(http, null, sessions, card, cards);
        var provider = new GdeiCardProvider(http, sessions, card);
        var charge = new ChargeService(http, null, null, null, null, sessions, card);
        request.setAttribute("sessionId", "s");
        request.addHeader("X-Device-ID", "device");
        var orders = mock(ChargeOrderService.class);
        denied(() -> service.cardInfoQuery("s"), () -> service.cardQuery("s", new CardQuery()),
                () -> service.cardLost("s", "p"), () -> provider.fetchCardInfo("s"),
                () -> provider.fetchTransactions("s", 2026, 1, 1), () -> charge.chargeRequest("s", 50),
                () -> new ChargeRequestController(charge, null, orders, sessions)
                        .chargeRequest(request, new ChargeRequestDTO()));
        verifyNoInteractions(orders);
    }

    @Test
    void rejectsBothLibraryRoutesAndDirectCalls() throws Exception {
        var collections = new CollectionQueryService(library, sessions);
        var books = new BookQueryService(sessions, collections, library);
        var controller = new LibraryController(collections, books);
        request.setAttribute("sessionId", "s");
        String detail = "opacUrl=b&search=k&schoolId=gdei";
        denied(() -> controller.search(request, "k", 1), () -> controller.detail(request, detail),
                () -> collections.collectionQuery("s", 1, "k"),
                () -> collections.getCollectionDetailByDetailURL("s", detail),
                () -> books.searchCollections("s", 1, "k"), () -> books.getCollectionDetail("s", detail),
                () -> books.getBorrowedBooks("s", "p"), () -> books.renewBook("s", "serial", "code"));
    }

    @Test
    void rejectsExamUpstreams() throws Exception {
        var cet = new CetQueryService(null, sessions, chsi);
        denied(() -> cet.cetIndex("s"), () -> cet.cetQuery("s", null),
                () -> cet.queryCetScore("s", "ticket", "name", "code"),
                () -> new GraduateExamService(null, chsi, sessions).queryPostgraduateScore("s", "n", "e", "i"));
    }

    @Test
    void rejectsBeforeCasOrCachedCertificateRead() throws Exception {
        var dao = mock(UserCertificateDao.class);
        var real = new UserCertificateService(null, http, dao, null, null, null);
        var user = new User("west:Student01", "synthetic");
        when(dao.queryUserLoginCertificate("s")).thenReturn(user);
        denied(() -> real.getUserSessionCertificate("s"),
                () -> real.verifyCurrentPassword(user.getUsername(), "p"),
                () -> real.syncUpdateSessionCertificate("s", user.getUsername(), "p"),
                () -> real.asyncUpdateSessionCertificate("s", user),
                () -> new GdeiCasAuthProvider(sessions, null).authenticate("s", user.getUsername(), "Student01", "p", false),
                () -> new AccountDeletionService(List.of(), sessions, null, null, null).checkAccountDeletability("s", "p"));
        // The request identity must also win over legacy arguments and an empty store.
        var empty = mock(UserCertificateDao.class);
        var expired = new UserCertificateService(null, http, empty, null, null, null);
        var failure = assertThrows(FeatureNotEnabledException.class, () -> expired.getUserSessionCertificate("s"));
        assertEquals(200, new GlobalRestExceptionHandler().handleFeatureNotEnabledException(failure, request)
                .getStatusCode().value());
        assertThrows(FeatureNotEnabledException.class, () -> expired.verifyCurrentPassword("owner", "p"));
        assertThrows(FeatureNotEnabledException.class, () -> expired.syncUpdateSessionCertificate("s", "owner", "p"));
        assertThrows(FeatureNotEnabledException.class, () -> expired.asyncUpdateSessionCertificate("s", new User("owner")));
        assertThrows(FeatureNotEnabledException.class, () -> new GdeiCasAuthProvider(sessions, null)
                .authenticate("s", "owner", "owner", "p", false));
        verify(sessions, never()).syncUpdateSessionCertificate(any(), any(), any());
        verifyNoInteractions(empty, http);
        verify(dao).queryUserLoginCertificate("s");
        verifyNoMoreInteractions(dao);
    }

    @Test
    void missingOrOptionalIdentityLeavesDefaultCardRoutingAndAnonymousSearchAlone() throws Exception {
        var service = new CardQueryService(http, null, sessions, card, cards);
        var provider = mock(CardProvider.class);
        when(cards.forUser(null)).thenReturn(provider);
        service.cardInfoQuery(null);
        service.cardInfoQuery("unknown");
        verify(cards, times(2)).forUser(null);
        verify(provider).fetchCardInfo(null);
        verify(provider).fetchCardInfo("unknown");
        var search = new CollectionQueryService(library, sessions);
        when(library.fetchCollectionListPage(1, "k")).thenReturn(Jsoup.parse(""));
        when(sessions.getUserLoginCertificate("empty")).thenReturn(new User());
        for (String id : new String[]{null, "", "unknown", "empty"}) assertNull(search.collectionQuery(id, 1, "k"));
        verify(library, times(4)).fetchCollectionListPage(1, "k");
    }

    @Test
    void expiryPreservesRequiredLoginDereferencesBeforeRoutingVerificationAndOrders() throws Exception {
        filtered("owner");
        var grades = new GradeService(sessions, null, academic);
        var schedules = new ScheduleService(null, sessions, null, edu, academic);
        var orders = mock(ChargeOrderService.class);
        var charges = mock(ChargeService.class);
        request.addHeader("X-Device-ID", "device");
        var missing = assertThrowsExactly(NullPointerException.class, () -> grades.queryGrade("s", null));
        assertEquals(500, new GlobalRestExceptionHandler().handleException(missing, request).getStatusCode().value());
        assertThrowsExactly(NullPointerException.class, () -> grades.updateGradeCache("s"));
        assertThrowsExactly(NullPointerException.class, () -> schedules.querySchedule("s", 1));
        assertThrowsExactly(NullPointerException.class, () -> schedules.updateScheduleCache("s"));
        assertThrowsExactly(NullPointerException.class, () -> new ChargeRequestController(charges, null, orders, sessions)
                .chargeRequest(request, new ChargeRequestDTO()));
        assertThrowsExactly(NullPointerException.class, () -> new AccountDeletionService(List.of(), sessions, null, null, null)
                .checkAccountDeletability("s", "p"));
        verify(sessions, times(7)).getUserLoginCertificate("s");
        verify(sessions, never()).verifyCurrentPassword(any(), any());
        verifyNoInteractions(academic, edu, orders, charges, http);
    }

    @Test
    void expiryKeepsFreshCasVerificationAndExplicitLoginRefresh() throws Exception {
        filtered("owner");
        var dao = mock(UserCertificateDao.class);
        var real = new UserCertificateService(null, http, dao, null, "https://school.invalid/login", null);
        var client = mock(CloseableHttpClient.class);
        when(http.getHttpClient(any(), eq(false), eq(15))).thenReturn(new HttpClientSession(client, null));
        when(client.execute(any(HttpUriRequest.class))).thenThrow(new IOException());
        assertThrowsExactly(NetWorkTimeoutException.class, () -> real.verifyCurrentPassword("owner", "p"));
        assertThrowsExactly(NetWorkTimeoutException.class,
                () -> new GdeiCasAuthProvider(real, null).authenticate("s", "owner", "owner", "p", false));
        assertThrowsExactly(NetWorkTimeoutException.class, () -> real.asyncUpdateSessionCertificate("s", new User("owner", "p")));
        verify(client, times(3)).execute(any(HttpUriRequest.class));
        verify(dao, times(2)).queryUserSessionCertificate("s");
        verifyNoMoreInteractions(dao);
    }

    @Test
    void expiryStillAllowsCachedCampusCredentialAndMissStillDereferencesLogin() throws Exception {
        filtered("owner");
        var dao = mock(UserCertificateDao.class);
        var real = new UserCertificateService(null, http, dao, null, null, null);
        var cached = new UserCertificateEntity();
        when(dao.queryUserSessionCertificate("s")).thenReturn(cached, (UserCertificateEntity) null);
        assertSame(cached, real.getUserSessionCertificate("s"));
        assertThrowsExactly(NullPointerException.class, () -> real.getUserSessionCertificate("s"));
        var reads = inOrder(dao);
        reads.verify(dao, times(2)).queryUserSessionCertificate("s");
        reads.verify(dao).queryUserLoginCertificate("s");
        verifyNoMoreInteractions(dao, http);
    }

    @Test
    void expiryKeepsAcademicEvaluationAndRoomUpstreamCallsOnCacheHit() throws Exception {
        filtered("owner");
        var dao = mock(UserCertificateDao.class);
        var real = new UserCertificateService(null, http, dao, null, null, null);
        when(dao.queryUserSessionCertificate("s")).thenReturn(new UserCertificateEntity());
        var provider = new GdeiAcademicProvider(real, edu);
        when(edu.fetchGradeListPage(eq("s"), any())).thenThrow(new IOException());
        when(edu.fetchScheduleDocument(eq("s"), any())).thenThrow(new IOException());
        when(edu.fetchEduMainPage(eq("s"), any())).thenThrow(new IOException());
        when(edu.fetchSpareRoomInitialDocument(eq("s"), any())).thenThrow(new IOException());
        assertThrowsExactly(NetWorkTimeoutException.class, () -> provider.fetchGrades("s", 0));
        assertThrowsExactly(NetWorkTimeoutException.class, () -> provider.fetchStudentSchedule("s"));
        assertThrowsExactly(NetWorkTimeoutException.class, () -> new EvaluateService(real, edu).teacherEvaluate("s", true));
        assertThrowsExactly(NetWorkTimeoutException.class, () -> new SpareRoomService(real, edu).querySpareRoom("s", null));
        verify(edu).fetchGradeListPage(eq("s"), any());
        verify(edu).fetchScheduleDocument(eq("s"), any());
        verify(edu).fetchEduMainPage(eq("s"), any());
        verify(edu).fetchSpareRoomInitialDocument(eq("s"), any());
        verify(dao, times(4)).queryUserSessionCertificate("s");
        verifyNoMoreInteractions(edu, dao, http);
    }

    @Test
    void expiryKeepsTeacherLookupAndLogin() throws Exception {
        filtered("owner");
        var teacher = new TeacherLoginService("https://school.invalid", http, null, sessions);
        var schedules = new ScheduleService(teacher, sessions, null, edu, academic);
        when(edu.fetchTeacherScheduleDocument("s", "teacher", "name", "2026", "1"))
                .thenThrow(new ServerErrorException("需要重新登录"));
        var client = mock(CloseableHttpClient.class);
        when(http.getHttpClient("s", false, 15)).thenReturn(new HttpClientSession(client, new BasicCookieStore()));
        when(client.execute(any(HttpUriRequest.class))).thenThrow(new IOException());
        assertThrowsExactly(NetWorkTimeoutException.class,
                () -> schedules.teacherScheduleQuery("s", "teacher", "p", "2026", "1", "name"));
        verify(edu).fetchTeacherScheduleDocument("s", "teacher", "name", "2026", "1");
        verify(client).execute(any(HttpUriRequest.class));
        verify(sessions).getUserLoginCertificate("s");
    }

    private CloseableHttpClient cachedCardSession() throws Exception {
        var cached = new UserCertificateEntity();
        cached.setUser(new User("owner", "p"));
        when(sessions.getUserSessionCertificate("s")).thenReturn(cached);
        var client = mock(CloseableHttpClient.class);
        when(http.getHttpClient(eq("s"), anyBoolean(), eq(15)))
                .thenReturn(new HttpClientSession(client, new BasicCookieStore()));
        doThrow(new PasswordIncorrectException()).when(card).establishCardSession(eq(client), eq("owner"), eq("p"), anyBoolean());
        return client;
    }

    @Test
    void expiryRoutesBothCardQueriesWithNullAndKeepsLossAndDirectCharge() throws Exception {
        filtered("owner");
        var client = cachedCardSession();
        var service = new CardQueryService(http, null, sessions, card, cards);
        when(cards.forUser(null)).thenReturn(new GdeiCardProvider(http, sessions, card));
        assertThrowsExactly(PasswordIncorrectException.class, () -> service.cardInfoQuery("s"));
        assertThrowsExactly(PasswordIncorrectException.class, () -> service.cardQuery("s", new CardQuery()));
        assertThrowsExactly(PasswordIncorrectException.class, () -> service.cardLost("s", "p"));
        assertThrowsExactly(PasswordIncorrectException.class,
                () -> new ChargeService(http, null, null, null, null, sessions, card).chargeRequest("s", 50));
        verify(cards, times(2)).forUser(null);
        verify(card, times(3)).establishCardSession(client, "owner", "p", true);
        verify(card).establishCardSession(client, "owner", "p", false);
        verifyNoMoreInteractions(card, cards);
    }

    @Test
    void expiryAtProcessingDoesNotInsertAnotherLoginCheckBeforePayment() throws Exception {
        filtered("owner");
        request.addHeader("X-Device-ID", "device");
        var client = cachedCardSession();
        var orders = mock(ChargeOrderService.class);
        var order = new ChargeOrderEntity();
        order.setOrderId("one");
        when(orders.createOrder("owner", 50, null, null, null, "device")).thenReturn(order);
        when(sessions.getUserLoginCertificate("s")).thenReturn(new User("owner"));
        doAnswer(call -> {
            doReturn(null).when(sessions).getUserLoginCertificate("s");
            return null;
        }).when(orders).markProcessing("one");
        var charge = new ChargeService(http, null, null, null, null, sessions, card);
        var body = new ChargeRequestDTO();
        body.setAmount(50);
        body.setPassword("p");
        assertThrowsExactly(PasswordIncorrectException.class,
                () -> new ChargeRequestController(charge, null, orders, sessions).chargeRequest(request, body));
        var flow = inOrder(sessions, orders, card);
        flow.verify(sessions).verifyCurrentPassword("owner", "p");
        flow.verify(orders).createOrder("owner", 50, null, null, null, "device");
        flow.verify(orders).markProcessing("one");
        flow.verify(sessions).getUserSessionCertificate("s");
        flow.verify(card).establishCardSession(client, "owner", "p", false);
        verify(sessions, times(2)).getUserLoginCertificate("s");
    }

    @Test
    void expiryKeepsBothCataloguePathsAndRenewalAfterBorrowVerification() throws Exception {
        filtered("owner");
        var collections = new CollectionQueryService(library, sessions);
        var books = new BookQueryService(sessions, collections, library);
        var controller = new LibraryController(collections, books);
        String detail = "opacUrl=b&search=k&schoolId=gdei";
        when(library.fetchCollectionListPage(1, "k")).thenReturn(Jsoup.parse(""));
        when(library.fetchCollectionDetailPage("b", "k", "gdei", "title", "1", "3")).thenReturn(Jsoup.parse(""));
        controller.search(request, "k", 1);
        controller.detail(request, detail);
        assertNull(collections.getCollectionDetailByDetailURL("s", ""));
        assertNotNull(books.searchCollections("s", 1, "k"));
        assertNull(books.getCollectionDetail("s", detail));
        verify(library, times(2)).fetchCollectionListPage(1, "k");
        verify(library, times(2)).fetchCollectionDetailPage("b", "k", "gdei", "title", "1", "3");

        var cached = new UserCertificateEntity();
        cached.setNumber("card");
        when(sessions.getUserSessionCertificate("s")).thenReturn(cached);
        when(library.fetchBorrowedBooksPage("s", "card", "p")).thenAnswer(call -> {
            doReturn(null).when(sessions).getUserLoginCertificate("s");
            return Jsoup.parse("");
        });
        when(library.renewBook("s", "sn", "code")).thenReturn(LibraryRenewResult.fromOpac(1, "ok"));
        var body = new LibraryController.LibraryRenewRequest();
        body.setSn("sn");
        body.setCode("code");
        body.setPassword("p");
        assertTrue(books.getBorrowedBooks("s", "p").isEmpty());
        doReturn(new User("owner")).when(sessions).getUserLoginCertificate("s");
        controller.renew(request, body);
        var flow = inOrder(library);
        flow.verify(library, times(2)).fetchBorrowedBooksPage("s", "card", "p");
        flow.verify(library).renewBook("s", "sn", "code");
        verify(sessions).getUserLoginCertificate("s");
        verifyNoMoreInteractions(library);
    }

    @Test
    void expiryKeepsCetAndGraduateExamCalls() throws Exception {
        filtered("owner");
        var cet = new CetQueryService(null, sessions, chsi);
        when(chsi.fetchCetCaptchaImageBase64("s")).thenReturn("image");
        when(chsi.fetchCetQueryPage("s", "ticket", "name", "code")).thenReturn(Jsoup.parse(""));
        assertEquals("image", cet.cetIndex("s"));
        assertThrowsExactly(ServerErrorException.class, () -> cet.queryCetScore("s", "ticket", "name", "code"));
        when(chsi.fetchPostgraduateCjcxPage()).thenReturn(Jsoup.parse("<form name='cjcxForm'></form>"));
        when(chsi.submitPostgraduateQuery("n", "e", "i", null))
                .thenReturn(Jsoup.parse("<div class='container clearfix'><div class='zx-no-answer'></div></div>"));
        assertNull(new GraduateExamService(null, chsi, sessions).queryPostgraduateScore("s", "n", "e", "i"));
        verify(chsi).fetchCetCaptchaImageBase64("s");
        verify(chsi).fetchCetQueryPage("s", "ticket", "name", "code");
        verify(chsi).fetchPostgraduateCjcxPage();
        verify(chsi).submitPostgraduateQuery("n", "e", "i", null);
        verifyNoMoreInteractions(chsi);
        verify(sessions).getUserLoginCertificate("s");
    }

    @Test
    void bothBatchesSkipUnknownNamespacesAndContinueAfterFailures() throws Exception {
        var users = List.of(new User("closed:Student01"), new User("removed:Student01"),
                new User("invalid:"), new User("bad"), new User("failed"), new User("next", "p"));
        var candidates = mock(CacheAllowUserProvider.class);
        var consent = mock(CampusCredentialService.class);
        var login = mock(UserLoginService.class);
        var provider = mock(AcademicProvider.class);
        var grades = mock(GradeDao.class);
        var schedules = mock(ScheduleDao.class);
        when(candidates.listCacheAllowUsers()).thenReturn(users);
        when(consent.filterUsersWithEffectiveQuickAuth(users)).thenReturn(users);
        when(academic.forUser("bad")).thenThrow(new IllegalStateException("lookup"));
        when(academic.forUser("failed")).thenReturn(provider);
        when(academic.forUser("next")).thenReturn(provider);
        when(provider.usesCache()).thenReturn(true);
        when(grades.queryGrade("failed")).thenThrow(new IllegalStateException("cache"));
        when(schedules.querySchedule("failed")).thenThrow(new IllegalStateException("cache"));
        var gradeJob = new GradeCronService(Runnable::run, login, mock(GradeService.class),
                candidates, grades, consent, academic);
        var scheduleJob = new ScheduleCronService(Runnable::run, login, mock(ScheduleService.class),
                candidates, schedules, consent, academic);
        gradeJob.synchronizeGradeData();
        scheduleJob.synchronizeScheduleData();
        assertNull(gradeJob.asyncQueryGrade(new Semaphore(1), users.get(0)).join());
        assertNull(scheduleJob.asyncQuerySchedule(new Semaphore(1), users.get(1)).join());
        for (String name : List.of("bad", "failed", "next")) verify(academic, times(2)).forUser(name);
        verify(login, times(5)).loginWithStoredPrincipal(anyString(), eq("next"), eq("p"));
        verifyNoMoreInteractions(academic, login);
    }
}
