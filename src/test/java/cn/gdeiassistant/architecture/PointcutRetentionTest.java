package cn.gdeiassistant.architecture;

import org.aspectj.lang.annotation.Aspect;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PointcutRetentionTest {
    private static final Pattern ANNOTATION = Pattern.compile("@annotation\\s*\\(\\s*([^)]*?)\\s*\\)");

    @Test
    void annotationPointcutsRequireRuntimeRetention() throws ClassNotFoundException {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Aspect.class));
        Set<Class<?>> types = new LinkedHashSet<>();
        for (var bean : scanner.findCandidateComponents("cn.gdeiassistant")) {
            for (Method method : Class.forName(bean.getBeanClassName()).getDeclaredMethods()) {
                collectAnnotationTypes(method, types);
            }
        }

        assertFalse(types.isEmpty(), "No @annotation pointcuts discovered");
        var violations = types.stream().filter(type -> {
            Retention retention = type.getAnnotation(Retention.class);
            return !type.isAnnotation() || retention == null || retention.value() != RetentionPolicy.RUNTIME;
        }).toList();
        assertTrue(violations.isEmpty(), "Pointcuts require RUNTIME retention: " + violations);
    }

    private static void collectAnnotationTypes(Method method, Set<Class<?>> types) throws ClassNotFoundException {
        for (var advice : method.getDeclaredAnnotations()) {
            if (!advice.annotationType().getPackageName().equals(Aspect.class.getPackageName())) {
                continue;
            }
            for (var attribute : AnnotationUtils.getAnnotationAttributes(advice).values()) {
                if (attribute instanceof String expression) {
                    var matcher = ANNOTATION.matcher(expression);
                    while (matcher.find()) {
                        types.add(annotationType(method, matcher.group(1)));
                    }
                }
            }
        }
    }

    private static Class<?> annotationType(Method method, String reference) throws ClassNotFoundException {
        // @annotation(name) can bind an advice parameter instead of naming the type directly.
        for (var parameter : method.getParameters()) {
            if (parameter.getName().equals(reference)) {
                return parameter.getType();
            }
        }
        return Class.forName(reference);
    }
}
