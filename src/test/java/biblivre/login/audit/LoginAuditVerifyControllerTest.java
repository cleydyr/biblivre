package biblivre.login.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import biblivre.core.SchemaThreadLocal;
import biblivre.core.schemas.SchemaBO;
import biblivre.login.LoginBO;
import biblivre.login.LoginDTO;
import biblivre.login.audit.LoginAuditVerifyController.VerifyRequest;
import biblivre.login.audit.LoginAuditVerifyController.VerifyResponse;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class LoginAuditVerifyControllerTest {

    private static final String KEY = "real-internal-key";

    private LoginBO loginBO;
    private SchemaBO schemaBO;
    private LoginAuditVerifyController controller;

    @BeforeEach
    void setUp() {
        loginBO = mock(LoginBO.class);
        schemaBO = mock(SchemaBO.class);
        controller = new LoginAuditVerifyController(loginBO, schemaBO, KEY);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"wrong", "real-internal-ke", "dev-internal-key"})
    void rejectsWrongOrMissingKey(String key) {
        ResponseEntity<VerifyResponse> response =
                controller.verify(key, new VerifyRequest("lib", "admin", "pw"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().valid()).isFalse();
        verifyNoInteractions(loginBO, schemaBO);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "dev-internal-key"})
    void rejectsEveryRequestWithoutRealConfiguredKey(String configured) {
        controller = new LoginAuditVerifyController(loginBO, schemaBO, configured);

        ResponseEntity<VerifyResponse> response =
                controller.verify(configured, new VerifyRequest("lib", "admin", "pw"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        verifyNoInteractions(loginBO, schemaBO);
    }

    @Test
    void rejectsIncompleteRequest() {
        assertThat(controller.verify(KEY, new VerifyRequest(null, "admin", "pw")).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.verify(KEY, new VerifyRequest("lib", null, "pw")).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(controller.verify(KEY, new VerifyRequest("lib", "admin", null)).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(loginBO, schemaBO);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                " ",
                "lib'; DROP TABLE logins; --",
                "lib\", public; --",
                "lib;select",
                "lib-a",
                "lib a",
                "pg_catalog",
                "public",
                "template",
                "lib\u0000"
            })
    void rejectsMalformedSchemaBeforeAnyLookup(String schema) {
        ResponseEntity<VerifyResponse> response =
                controller.verify(KEY, new VerifyRequest(schema, "admin", "pw"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().valid()).isFalse();
        verifyNoInteractions(loginBO, schemaBO);
    }

    @Test
    void rejectsSchemaThatIsNotLoaded() {
        when(schemaBO.isNotLoaded("unknown")).thenReturn(true);

        ResponseEntity<VerifyResponse> response =
                controller.verify(KEY, new VerifyRequest("unknown", "admin", "pw"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        verifyNoInteractions(loginBO);
    }

    @Test
    void checksCredentialsInTheLoadedSchema() {
        LoginDTO login = new LoginDTO();
        login.setId(42);
        login.setLogin("admin");
        AtomicReference<String> schemaSeen = new AtomicReference<>();

        when(schemaBO.isNotLoaded("lib")).thenReturn(false);
        when(loginBO.login("admin", "pw"))
                .thenAnswer(
                        invocation -> {
                            schemaSeen.set(SchemaThreadLocal.get());
                            return login;
                        });

        ResponseEntity<VerifyResponse> response =
                controller.verify(KEY, new VerifyRequest("lib", "admin", "pw"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(new VerifyResponse(true, 42, "admin"));
        assertThat(schemaSeen.get()).isEqualTo("lib");
    }

    @Test
    void reportsWrongCredentialsAsInvalid() {
        when(schemaBO.isNotLoaded("lib")).thenReturn(false);
        when(loginBO.login(any(), any())).thenReturn(null);

        ResponseEntity<VerifyResponse> response =
                controller.verify(KEY, new VerifyRequest("lib", "admin", "bad"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().valid()).isFalse();
    }
}
