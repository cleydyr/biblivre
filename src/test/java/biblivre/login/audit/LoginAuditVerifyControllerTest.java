package biblivre.login.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import biblivre.core.SchemaThreadLocal;
import biblivre.core.schemas.SchemaBO;
import biblivre.login.LoginBO;
import biblivre.login.LoginDTO;
import biblivre.login.audit.LoginAuditVerifyController.VerifyRequest;
import biblivre.login.audit.LoginAuditVerifyController.VerifyResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class LoginAuditVerifyControllerTest {

    private static final String CONFIGURED_API_KEY = "configured-internal-key";

    private LoginBO loginBO;
    private SchemaBO schemaBO;
    private LoginAuditVerifyController controller;

    @BeforeEach
    void setUp() {
        loginBO = mock(LoginBO.class);
        schemaBO = mock(SchemaBO.class);
        controller = new LoginAuditVerifyController(loginBO, schemaBO, CONFIGURED_API_KEY);
        SchemaThreadLocal.remove();
    }

    @AfterEach
    void tearDown() {
        SchemaThreadLocal.remove();
    }

    @Test
    void acceptsConfiguredApiKeyAndLoadedSchema() {
        LoginDTO login = new LoginDTO();
        login.setId(42);
        login.setLogin("librarian");
        when(schemaBO.isLoaded("mylibrary")).thenReturn(true);
        when(loginBO.login("librarian", "secret")).thenReturn(login);

        ResponseEntity<VerifyResponse> response =
                controller.verify(
                        CONFIGURED_API_KEY, new VerifyRequest("mylibrary", "librarian", "secret"));

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(new VerifyResponse(true, 42, "librarian"), response.getBody());
        verify(loginBO).login("librarian", "secret");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"wrong-key", "dev-internal-key", "configured-internal-key-extra"})
    void rejectsMissingOrWrongApiKey(String providedKey) {
        ResponseEntity<VerifyResponse> response =
                controller.verify(
                        providedKey, new VerifyRequest("mylibrary", "librarian", "secret"));

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertEquals(new VerifyResponse(false, 0, null), response.getBody());
        verifyNoInteractions(schemaBO, loginBO);
    }

    @Test
    void rejectsRequestsWhenConfiguredKeyIsBlank() {
        LoginAuditVerifyController blankKeyController =
                new LoginAuditVerifyController(loginBO, schemaBO, "  ");

        ResponseEntity<VerifyResponse> response =
                blankKeyController.verify(
                        "  ", new VerifyRequest("mylibrary", "librarian", "secret"));

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        verifyNoInteractions(schemaBO, loginBO);
    }

    @Test
    void rejectsRequestsWhenConfiguredKeyIsTheInsecureDefault() {
        LoginAuditVerifyController defaultKeyController =
                new LoginAuditVerifyController(
                        loginBO, schemaBO, LoginAuditApiKeys.INSECURE_DEFAULT_API_KEY);

        ResponseEntity<VerifyResponse> response =
                defaultKeyController.verify(
                        LoginAuditApiKeys.INSECURE_DEFAULT_API_KEY,
                        new VerifyRequest("mylibrary", "librarian", "secret"));

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        verifyNoInteractions(schemaBO, loginBO);
    }

    @Test
    void rejectsMissingCredentials() {
        ResponseEntity<VerifyResponse> response =
                controller.verify(
                        CONFIGURED_API_KEY, new VerifyRequest(null, "librarian", "secret"));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verifyNoInteractions(schemaBO, loginBO);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "foo'; DROP TABLE users; --",
                "foo\"; DROP TABLE users; --",
                "library;select",
                "missing library"
            })
    void rejectsMaliciousSchemaNamesBeforeTouchingTheDatabase(String schema) {
        ResponseEntity<VerifyResponse> response =
                controller.verify(
                        CONFIGURED_API_KEY, new VerifyRequest(schema, "librarian", "secret"));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verifyNoInteractions(schemaBO, loginBO);
    }

    @Test
    void rejectsUnloadedSchemaWithoutLoggingIn() {
        when(schemaBO.isLoaded("ghostlibrary")).thenReturn(false);

        ResponseEntity<VerifyResponse> response =
                controller.verify(
                        CONFIGURED_API_KEY,
                        new VerifyRequest("ghostlibrary", "librarian", "secret"));

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        verify(schemaBO).isLoaded("ghostlibrary");
        verify(loginBO, never()).login(anyString(), anyString());
    }

    @Test
    void returnsInvalidWhenCredentialsDoNotMatch() {
        when(schemaBO.isLoaded("mylibrary")).thenReturn(true);
        when(loginBO.login("librarian", "wrong")).thenReturn(null);

        ResponseEntity<VerifyResponse> response =
                controller.verify(
                        CONFIGURED_API_KEY, new VerifyRequest("mylibrary", "librarian", "wrong"));

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertFalse(response.getBody().valid());
    }

    @Test
    void constantTimeMatchAcceptsOnlyTheConfiguredKey() {
        assertTrue(LoginAuditApiKeys.matches(CONFIGURED_API_KEY, CONFIGURED_API_KEY));
        assertFalse(LoginAuditApiKeys.matches(CONFIGURED_API_KEY, "other-key"));
        assertFalse(LoginAuditApiKeys.matches(CONFIGURED_API_KEY, null));
        assertFalse(LoginAuditApiKeys.matches("", CONFIGURED_API_KEY));
        assertFalse(
                LoginAuditApiKeys.matches(
                        LoginAuditApiKeys.INSECURE_DEFAULT_API_KEY,
                        LoginAuditApiKeys.INSECURE_DEFAULT_API_KEY));
    }
}
