package cn.gdeiassistant.common.web;

import cn.gdeiassistant.common.annotation.SessionId;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;

import static org.junit.jupiter.api.Assertions.*;

class SessionIdArgumentResolverTest {

    private final SessionIdArgumentResolver resolver = new SessionIdArgumentResolver();
    private final MockHttpServletRequest request = new MockHttpServletRequest();

    private void handler(@SessionId String sessionId, String plain, @SessionId Object other) {
    }

    private MethodParameter parameter(int index) throws NoSuchMethodException {
        return new MethodParameter(getClass().getDeclaredMethod("handler", String.class, String.class, Object.class), index);
    }

    @Test
    void supportsOnlyAnnotatedStrings() throws Exception {
        assertTrue(resolver.supportsParameter(parameter(0)));
        assertFalse(resolver.supportsParameter(parameter(1)));
        assertFalse(resolver.supportsParameter(parameter(2)));
    }

    @Test
    void returnsRequestAttributeUnchanged() throws Exception {
        request.setAttribute("sessionId", " filtered ");
        assertEquals(" filtered ", resolver.resolveArgument(parameter(0), null, new ServletWebRequest(request), null));
    }

    @Test
    void missingAttributeHasNoFallback() throws Exception {
        request.addParameter("sessionId", "query");
        request.addHeader("sessionId", "header");
        request.getSession().setAttribute("sessionId", "session");
        assertNull(resolver.resolveArgument(parameter(0), null, new ServletWebRequest(request), null));
    }

    @Test
    void preservesStringCastForWrongType() {
        request.setAttribute("sessionId", 42);
        assertThrows(ClassCastException.class,
                () -> resolver.resolveArgument(parameter(0), null, new ServletWebRequest(request), null));
    }
}
