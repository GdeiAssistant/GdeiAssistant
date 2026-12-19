package cn.gdeiassistant.contract;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cn.gdeiassistant.common.annotation.QueryLogPersistence;
import cn.gdeiassistant.common.annotation.RecordIPAddress;
import cn.gdeiassistant.common.annotation.RequestLogPersistence;
import cn.gdeiassistant.common.annotation.RestQueryLogPersistence;
import cn.gdeiassistant.common.aspect.IPAddressAspect;
import cn.gdeiassistant.common.aspect.QueryLogAspect;
import cn.gdeiassistant.common.aspect.RequestLogAspect;
import cn.gdeiassistant.common.constant.ObservabilityConstants;
import cn.gdeiassistant.common.enums.ipaddress.IPAddressEnum;
import cn.gdeiassistant.common.spi.IPAddressRecorder;
import cn.gdeiassistant.common.spi.SessionCertificateProvider;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AnnotationProxyTest {
    @EnableAspectJAutoProxy(exposeProxy = true)
    static class ProxyConfig {}

    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final SessionCertificateProvider sessions = mock(SessionCertificateProvider.class);
    private final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/synthetic");
    private Handlers proxy;

    @BeforeEach
    void setUp() {
        request.setAttribute("sessionId", "synthetic-session");
        request.setRemoteAddr("192.0.2.4");
        var settings = new ObservabilityConstants(800, -1);
        context.register(ProxyConfig.class, Handlers.class);
        context.registerBean(RequestLogAspect.class, () -> new RequestLogAspect(settings, registry));
        context.registerBean(QueryLogAspect.class, () -> new QueryLogAspect(settings, registry));
        context.registerBean(IPAddressAspect.class, () -> new IPAddressAspect(mock(IPAddressRecorder.class), sessions));
        context.refresh();
        proxy = context.getBean(Handlers.class);
    }

    @AfterEach
    void close() {
        context.close();
        registry.close();
    }

    @Test
    void recordIPAddress() {
        proxy.record(request);
        verify(sessions).getUserLoginCertificate("synthetic-session");
    }

    @Test
    void requestLogPersistence() {
        var logger = (Logger) LoggerFactory.getLogger(RequestLogAspect.class);
        var logs = new ListAppender<ILoggingEvent>();
        logs.start();
        logger.addAppender(logs);
        try {
            assertSame(request, proxy.submit(request));
            assertTrue(logs.list.stream().anyMatch(event ->
                    event.getFormattedMessage().equals("RequestLog - handler:Handlers.submit")));
        } finally {
            logger.detachAppender(logs);
            logs.stop();
        }
    }

    @Test
    void queryLogPersistence() {
        assertSame(request, proxy.getSchedule(request));
        assertEquals(1, registry.get("query.slow")
                .tags("operation", "getSchedule", "category", "session").counter().count());
        assertNull(request.getSession(false));
    }

    @Test
    void restQueryLogPersistence() {
        assertSame(request, proxy.cardQuery(request));
        assertEquals(1, registry.get("query.slow")
                .tags("operation", "cardQuery", "category", "rest").counter().count());
    }

    static class Handlers {
        @RecordIPAddress(type = IPAddressEnum.LOGIN)
        public void record(HttpServletRequest request) {}

        @RequestLogPersistence
        public Object submit(HttpServletRequest request) { return request; }

        @QueryLogPersistence
        public Object getSchedule(HttpServletRequest request) { return request; }

        @RestQueryLogPersistence
        public Object cardQuery(HttpServletRequest request) { return request; }
    }
}
