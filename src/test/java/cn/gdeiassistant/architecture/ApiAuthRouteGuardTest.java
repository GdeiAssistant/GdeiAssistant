package cn.gdeiassistant.architecture;

import cn.gdeiassistant.common.constant.SettingConstantUtils;
import cn.gdeiassistant.core.social.websocket.SocialRealtimeHandler;
import cn.gdeiassistant.core.social.websocket.SocialWebSocketConfig;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.context.support.GenericWebApplicationContext;
import org.springframework.web.servlet.handler.SimpleUrlHandlerMapping;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.socket.config.annotation.ServletWebSocketHandlerRegistry;

import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class ApiAuthRouteGuardTest {

    private static final Set<String> NON_API_ROUTES = Set.of(
            "POST /cron/grade",    // CronController checks X-Cron-Secret before grade synchronization.
            "POST /cron/schedule", // CronController checks X-Cron-Secret before schedule synchronization.
            "POST /cron/news"      // CronController checks X-Cron-Secret before news collection.
    );

    private static Set<RequestMappingInfo> mappings;

    @BeforeAll
    static void discoverControllerMappings() throws ClassNotFoundException {
        // Let MVC combine class and method mappings without constructing any business services.
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Controller.class));
        var main = SettingConstantUtils.class.getProtectionDomain().getCodeSource();
        try (var context = new GenericWebApplicationContext()) {
            for (var bean : scanner.findCandidateComponents("cn.gdeiassistant")) {
                String name = bean.getBeanClassName();
                Class<?> type = Class.forName(name, false, ApiAuthRouteGuardTest.class.getClassLoader());
                if (main.equals(type.getProtectionDomain().getCodeSource())) {
                    bean.setLazyInit(true);
                    context.registerBeanDefinition(name, bean);
                }
            }
            context.registerBean(RequestMappingHandlerMapping.class);
            context.refresh();
            mappings = Set.copyOf(context.getBean(RequestMappingHandlerMapping.class).getHandlerMethods().keySet());
        }
    }

    @Test
    void onlyReviewedControllerRoutesMayLiveOutsideApi() {
        Set<String> outside = new TreeSet<>();
        for (var mapping : mappings) {
            for (String path : mapping.getPatternValues()) {
                if (SettingConstantUtils.matchesPath(path, "/api")) {
                    continue;
                }
                var methods = mapping.getMethodsCondition().getMethods();
                if (methods.isEmpty()) {
                    outside.add("* " + path);
                }
                methods.forEach(method -> outside.add(method + " " + path));
            }
        }
        assertEquals(NON_API_ROUTES, outside);
    }

    @Test
    void everyLoginExceptionHasARegisteredHandler() {
        Set<String> paths = new HashSet<>();
        for (var mapping : mappings) {
            paths.addAll(mapping.getPatternValues());
        }
        var registry = new ServletWebSocketHandlerRegistry();
        new SocialWebSocketConfig(mock(SocialRealtimeHandler.class)).registerWebSocketHandlers(registry);
        paths.addAll(((SimpleUrlHandlerMapping) registry.getHandlerMapping()).getUrlMap().keySet());

        for (String entry : SettingConstantUtils.LOGIN_INTERCEPTOR_EXCEPTION_LIST) {
            assertTrue(paths.stream().anyMatch(path -> SettingConstantUtils.matchesPath(path, entry)),
                    "No MVC or WebSocket handler for " + entry);
        }
        var publicRoutes = new TreeSet<String>();
        for (var mapping : mappings) {
            for (String path : mapping.getPatternValues()) {
                for (RequestMethod method : mapping.getMethodsCondition().getMethods()) {
                    if (SettingConstantUtils.isPublicRoute(method.name(), path)) publicRoutes.add(method + " " + path);
                }
            }
        }
        assertEquals(Set.of("GET /api/schools", "GET /api/school-submissions", "POST /api/school-submissions"), publicRoutes);
    }
}
