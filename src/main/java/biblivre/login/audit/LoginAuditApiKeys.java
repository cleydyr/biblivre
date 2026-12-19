package biblivre.login.audit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

final class LoginAuditApiKeys {
    static final String INSECURE_DEFAULT_API_KEY = "dev-internal-key";

    private LoginAuditApiKeys() {}

    static boolean isUsable(String apiKey) {
        return apiKey != null && !apiKey.isBlank() && !INSECURE_DEFAULT_API_KEY.equals(apiKey);
    }

    static boolean matches(String configuredApiKey, String providedApiKey) {
        if (!isUsable(configuredApiKey) || providedApiKey == null) {
            return false;
        }

        return MessageDigest.isEqual(
                configuredApiKey.getBytes(StandardCharsets.UTF_8),
                providedApiKey.getBytes(StandardCharsets.UTF_8));
    }
}
