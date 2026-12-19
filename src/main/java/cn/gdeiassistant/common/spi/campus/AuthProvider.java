package cn.gdeiassistant.common.spi.campus;

/** School-specific authentication. Only the raw username may be sent upstream. */
public interface AuthProvider {

    String authType();

    boolean supports(String schoolId);

    /**
     * Return the canonical raw username. Reject non-canonical input before writing
     * any account or certificate, and use the supplied principal for local writes.
     */
    String authenticate(String sessionId, String principal, String rawUsername,
                        String password, boolean persistCredential) throws Exception;
}
