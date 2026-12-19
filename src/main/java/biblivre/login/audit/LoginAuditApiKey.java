package biblivre.login.audit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Rules for the internal key shared with the Login Audit sidecar. */
public final class LoginAuditApiKey {

    public static final String PROPERTY = "login-audit.api-key";

    /** Placeholder that older configurations shipped with. It never counts as configured. */
    static final String LEGACY_DEFAULT = "dev-internal-key";

    private LoginAuditApiKey() {}

    /** Whether {@code key} is a real key: present, not blank and not the old placeholder. */
    public static boolean isConfigured(String key) {
        return key != null && !key.isBlank() && !LEGACY_DEFAULT.equals(key.strip());
    }

    /**
     * Compares the key sent by a caller against the configured key in constant time.
     *
     * @return {@code false} if no real key is configured or {@code provided} is missing
     */
    public static boolean matches(String configured, String provided) {
        if (!isConfigured(configured) || provided == null) {
            return false;
        }

        return MessageDigest.isEqual(
                configured.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8));
    }
}
