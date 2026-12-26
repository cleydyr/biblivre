package biblivre.login;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import biblivre.AbstractContainerDatabaseTest;
import biblivre.TestDatasourceConfiguration;
import biblivre.administration.setup.State;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.schemas.SchemaBO;
import biblivre.core.schemas.SchemaDTO;
import biblivre.core.utils.TextUtils;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * The SQL template has a public password, so it must be useless, and the initial password that
 * replaces it must be good for nothing but a change.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@Import({TestDatasourceConfiguration.class})
@ActiveProfiles("test")
class DefaultPasswordFlowTest extends AbstractContainerDatabaseTest {
    private static final String SCHEMA = "defaultpassword";
    private static final String DEFAULT_PASSWORD = "abracadabra";
    private static final String NEW_PASSWORD = "a better password";

    @LocalServerPort private int port;
    @Autowired private SchemaBO schemaBO;
    @Autowired private InitialAdminPassword initialAdminPassword;

    private final SchemaDTO schema = new SchemaDTO(SCHEMA, SCHEMA);

    @BeforeEach
    void createLibrary() {
        // createSchema writes to the setup log, which only exists after State.start().
        State.start();
        try {
            assertTrue(schemaBO.createSchema(schema, true, SCHEMA));
        } finally {
            State.finish();
        }
    }

    @AfterEach
    void deleteLibrary() {
        SchemaThreadLocal.withGlobalSchema(() -> schemaBO.deleteSchema(schema));
    }

    @Test
    void initialPasswordOnlyAllowsChangingItAndAdminCanBeRevoked() throws Exception {
        Browser browser = new Browser();

        assertFalse(
                browser.login(TextUtils.encodePasswordSHA(DEFAULT_PASSWORD)).getBoolean("success"),
                "the old SHA-1 hash must not work as a password");

        assertFalse(browser.login(DEFAULT_PASSWORD).getBoolean("success"));
        assertFalse(browser.changePassword(DEFAULT_PASSWORD, NEW_PASSWORD).getBoolean("success"));

        String initialPassword = schema.getInitialAdminPassword();
        JSONObject login = browser.login(initialPassword);
        assertTrue(login.getBoolean("success"));
        assertTrue(login.getBoolean("password_change_required"));
        assertTrue(browser.session().getBoolean("password_change_required"));
        assertFalse(browser.canListBackups());
        assertNotEquals(200, browser.reportTemplatesStatus());

        assertFalse(browser.changePassword(initialPassword, "Abracadabra").getBoolean("success"));
        assertFalse(browser.canListBackups());

        assertTrue(browser.changePassword(initialPassword, NEW_PASSWORD).getBoolean("success"));
        assertFalse(browser.session().getBoolean("password_change_required"));
        assertTrue(browser.canListBackups());
        assertEquals(200, browser.reportTemplatesStatus());

        Browser other = new Browser();
        assertFalse(other.login(initialPassword).getBoolean("success"));
        assertFalse(other.login(NEW_PASSWORD).getBoolean("password_change_required"));
        assertTrue(other.canListBackups());

        execute("UPDATE " + SCHEMA + ".logins SET admin = false WHERE id = 1");

        Browser revoked = new Browser();
        assertTrue(revoked.login(NEW_PASSWORD).getBoolean("success"));
        assertFalse(revoked.canListBackups());
    }

    @Test
    void restoredLibraryDoesNotBringTheDefaultPasswordBack() throws Exception {
        Browser browser = new Browser();
        String initialPassword = schema.getInitialAdminPassword();
        browser.login(initialPassword);
        browser.changePassword(initialPassword, NEW_PASSWORD);
        assertEquals(200, browser.reportTemplatesStatus());

        byte[] salt = TextUtils.generatePasswordSalt();
        String hash =
                HexFormat.of().formatHex(TextUtils.encodeSaltedPassword(DEFAULT_PASSWORD, salt));

        execute(
                "UPDATE %s.logins SET password_salt = '\\x%s', salted_password = '\\x%s'"
                                .formatted(SCHEMA, HexFormat.of().formatHex(salt), hash)
                        + ", password_change_required = false WHERE id = 1");

        assertFalse(new Browser().login(DEFAULT_PASSWORD).getBoolean("success"));

        Optional<String> password =
                SchemaThreadLocal.withSchema(
                        SCHEMA, () -> initialAdminPassword.replaceShippedPasswords());

        assertTrue(browser.login(password.orElseThrow()).getBoolean("password_change_required"));
        assertNotEquals(
                200,
                browser.reportTemplatesStatus(),
                "the earlier login must not stay authenticated in the same session");
        assertTrue(
                SchemaThreadLocal.withSchema(
                                SCHEMA, () -> initialAdminPassword.replaceShippedPasswords())
                        .isEmpty(),
                "a password that is not the default one must stay");
    }

    private static void execute(String sql) throws Exception {
        try (Connection connection =
                        DriverManager.getConnection(
                                postgreSQLContainer.getJdbcUrl(),
                                postgreSQLContainer.getUsername(),
                                postgreSQLContainer.getPassword());
                Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private class Browser {
        private final HttpClient client =
                HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

        JSONObject login(String password) throws Exception {
            return post(
                    Map.of(
                            "module", "login",
                            "action", "login",
                            "username", "admin",
                            "password", password));
        }

        JSONObject session() throws Exception {
            return post(Map.of("module", "login", "action", "session"));
        }

        JSONObject changePassword(String current, String next) throws Exception {
            return post(
                    Map.of(
                            "module", "login",
                            "action", "change_password",
                            "current_password", current,
                            "new_password", next,
                            "repeat_password", next));
        }

        boolean canListBackups() throws Exception {
            return post(Map.of("module", "administration.backup", "action", "list"))
                    .getBoolean("success");
        }

        int reportTemplatesStatus() throws Exception {
            HttpRequest request = request("/api/v2/report_template").GET().build();

            return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
        }

        private JSONObject post(Map<String, String> parameters) throws Exception {
            String body =
                    parameters.entrySet().stream()
                            .map(
                                    entry ->
                                            entry.getKey()
                                                    + "="
                                                    + URLEncoder.encode(
                                                            entry.getValue(),
                                                            StandardCharsets.UTF_8))
                            .collect(Collectors.joining("&", "controller=json&", ""));

            HttpRequest request =
                    request("/")
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .POST(HttpRequest.BodyPublishers.ofString(body))
                            .build();

            return new JSONObject(
                    client.send(request, HttpResponse.BodyHandlers.ofString()).body());
        }

        private HttpRequest.Builder request(String path) {
            return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                    .header("X-Biblivre-Schema", SCHEMA);
        }
    }
}
