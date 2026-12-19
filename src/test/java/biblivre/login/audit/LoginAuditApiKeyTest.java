package biblivre.login.audit;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class LoginAuditApiKeyTest {

    private static final String KEY = "s3cr3t-login-audit-key";

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t", "dev-internal-key", " dev-internal-key "})
    void missingBlankOrLegacyDefaultKeyIsNotConfigured(String key) {
        assertThat(LoginAuditApiKey.isConfigured(key)).isFalse();
    }

    @Test
    void realKeyIsConfigured() {
        assertThat(LoginAuditApiKey.isConfigured(KEY)).isTrue();
    }

    @Test
    void acceptsTheConfiguredKey() {
        assertThat(LoginAuditApiKey.matches(KEY, new String(KEY))).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(
            strings = {
                "wrong",
                "s3cr3t-login-audit-ke",
                "s3cr3t-login-audit-key ",
                "S3CR3T-LOGIN-AUDIT-KEY",
                "dev-internal-key"
            })
    void rejectsWrongOrMissingKey(String provided) {
        assertThat(LoginAuditApiKey.matches(KEY, provided)).isFalse();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "dev-internal-key"})
    void rejectsEveryKeyWhenNoRealKeyIsConfigured(String configured) {
        assertThat(LoginAuditApiKey.matches(configured, configured)).isFalse();
        assertThat(LoginAuditApiKey.matches(configured, "dev-internal-key")).isFalse();
        assertThat(LoginAuditApiKey.matches(configured, "")).isFalse();
    }

    @Test
    void comparesUtf8Bytes() {
        String key = "chave-açúcar-密钥";

        assertThat(LoginAuditApiKey.matches(key, "chave-açúcar-密钥")).isTrue();
        assertThat(LoginAuditApiKey.matches(key, "chave-acucar-密钥")).isFalse();
    }
}
