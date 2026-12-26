package cn.gdeiassistant.common.spi.campus;

/** Identifies the configured authentication endpoint for a school-scoped login. */
public interface SchoolLoginBinding {
    String bindingFor(String schoolId);

    default boolean isDirectorySchool(String schoolId) {
        return false;
    }
}
