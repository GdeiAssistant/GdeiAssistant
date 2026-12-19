package cn.gdeiassistant.common.spi.campus;

import cn.gdeiassistant.common.pojo.entity.User;
import cn.gdeiassistant.common.validgroup.user.UserLoginValidGroup;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class SchoolPrincipalTest {

    @Test
    void preservesCaseAndRoundTripsAtBothLimits() {
        for (String id : new String[]{"gdei", "demo", "a1", "west", "abcdefgh"}) {
            boolean legacy = id.equals("gdei") || id.equals("demo");
            int limit = legacy ? 20 : Math.min(20, 23 - id.length());
            String raw = "Ab_9.@-" + "x".repeat(limit - 7);
            var principal = SchoolPrincipal.compose(id, raw);
            assertEquals(principal, SchoolPrincipal.parse(principal.value()));
            assertEquals(raw, principal.rawUsername());
            assertEquals(legacy ? null : id, principal.namespace());
            assertThrows(IllegalArgumentException.class, () -> SchoolPrincipal.compose(id, raw + "x"));
        }
        assertEquals("Student", SchoolPrincipal.compose("gdei", "Student").value());
        assertEquals("Student", SchoolPrincipal.compose("demo", "Student").value());
        assertEquals("west:Student", SchoolPrincipal.compose("west", " Student ").value());
    }

    @Test
    void entityAcceptsFullLengthPrincipal() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var user = new User("west:" + "x".repeat(19), "synthetic");
            assertTrue(factory.getValidator().validate(user, UserLoginValidGroup.class).isEmpty());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "a:b", "123456789012345678901"})
    void rejectsInvalidClientNamesAtEverySchool(String raw) {
        for (String id : new String[]{"gdei", "demo", "west"}) {
            assertThrows(IllegalArgumentException.class, () -> SchoolPrincipal.compose(id, raw));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"x y", "x：y", "x%3Ay", "x/y", "学生", "x\ny"})
    void legacyNamesRoundTripExactlyWithoutTheForeignCharacterRestriction(String raw) {
        for (String id : new String[]{"gdei", "demo"}) {
            var principal = SchoolPrincipal.compose(id, raw);
            assertEquals(raw, principal.value());
            assertEquals(principal, SchoolPrincipal.parse(raw));
        }
        assertThrows(IllegalArgumentException.class, () -> SchoolPrincipal.compose("west", raw));
        assertThrows(IllegalArgumentException.class, () -> SchoolPrincipal.parse("west:" + raw));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "west: x ", ":name", "aa:", "a:name", "a_b:name", "a-b:name", "2x:name", "WEST:name",
            "abcdefghi:name", "gdei:name", "demo:name", "west:west:name", "west:12345678901234567890"})
    void rejectsInvalidStoredValues(String stored) {
        assertThrows(IllegalArgumentException.class, () -> SchoolPrincipal.parse(stored));
    }
}
