package biblivre.login;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import biblivre.core.SchemaThreadLocal;
import biblivre.core.utils.TextUtils;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InitialAdminPasswordTest {
    private static final String CONFIGURED = "chosen by the operator";

    private final LoginDAO loginDAO = mock(LoginDAO.class);

    @BeforeEach
    void acceptReplacement() {
        when(loginDAO.replacePassword(any(), any())).thenReturn(true);
    }

    @Test
    void aPasswordChangedMeanwhileIsNotAnnounced() {
        when(loginDAO.replacePassword(any(), any())).thenReturn(false);

        assertTrue(replace("library", "").isEmpty());
    }

    @Test
    void newInstallationUsesTheConfiguredPassword() {
        assertEquals(Optional.of(CONFIGURED), replace("global", CONFIGURED));
        assertEquals(Optional.of(CONFIGURED), replace("single", CONFIGURED));
    }

    @Test
    void libraryCreatedLaterNeverSharesTheConfiguredPassword() {
        String first = replace("library_a", CONFIGURED).orElseThrow();
        String second = replace("library_b", CONFIGURED).orElseThrow();

        assertNotEquals(CONFIGURED, first);
        assertNotEquals(first, second);
        assertEquals(20, first.length());
    }

    @Test
    void theDefaultPasswordCannotBeConfigured() {
        assertNotEquals("abracadabra", replace("single", "abracadabra").orElseThrow());
        assertEquals(20, replace("single", " ").orElseThrow().length());
    }

    @Test
    void aPasswordChosenByTheLibraryStays() {
        when(loginDAO.listAdmins()).thenReturn(List.of(admin("their own", false)));

        assertTrue(replaceIn("library", "").isEmpty());
        verify(loginDAO, never()).replacePassword(any(), any());
    }

    @Test
    void findsTheDefaultPasswordBehindALegacyHash() {
        when(loginDAO.listAdmins())
                .thenReturn(List.of(admin(TextUtils.encodePasswordSHA("abracadabra"), true)));

        assertTrue(replaceIn("library", "").isPresent());
    }

    private Optional<String> replace(String schema, String configured) {
        when(loginDAO.listAdmins()).thenReturn(List.of(admin("abracadabra", false)));

        return replaceIn(schema, configured);
    }

    private Optional<String> replaceIn(String schema, String configured) {
        InitialAdminPassword initialAdminPassword =
                new InitialAdminPassword(loginDAO, new InitialAdminPasswordProperties(configured));

        return SchemaThreadLocal.withSchema(
                schema, () -> initialAdminPassword.replaceShippedPasswords());
    }

    private static LoginDTO admin(String secret, boolean legacy) {
        byte[] salt = TextUtils.generatePasswordSalt();

        LoginDTO login = new LoginDTO();
        login.setId(1);
        login.setLogin("admin");
        login.setAdmin(true);
        login.setLegacyPassword(legacy);
        login.setPasswordSalt(salt);
        login.setSaltedPassword(TextUtils.encodeSaltedPassword(secret, salt));

        return login;
    }
}
