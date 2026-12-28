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
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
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

/** Login must not reuse the anonymous session id, and logout must end the whole session. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@Import({TestDatasourceConfiguration.class})
@ActiveProfiles("test")
class LoginSessionTest extends AbstractContainerDatabaseTest {
    private static final String PASSWORD = "a better password";
    private static final String SESSION_COOKIE = "JSESSIONID=";

    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    @LocalServerPort private int port;
    @Autowired private SchemaBO schemaBO;

    private final SchemaDTO first = new SchemaDTO("loginsession1", "loginsession1");
    private final SchemaDTO second = new SchemaDTO("loginsession2", "loginsession2");

    @BeforeEach
    void createLibraries() {
        for (SchemaDTO schema : List.of(first, second)) {
            // createSchema writes to the setup log, which only exists after State.start().
            State.start();
            try {
                assertTrue(schemaBO.createSchema(schema, true, schema.getSchema()));
            } finally {
                State.finish();
            }
        }
    }

    @AfterEach
    void deleteLibraries() {
        for (SchemaDTO schema : List.of(first, second)) {
            SchemaThreadLocal.withGlobalSchema(() -> schemaBO.deleteSchema(schema));
        }
    }

    @Test
    void loginAndPasswordChangeReplaceTheSessionId() throws Exception {
        Browser browser = new Browser(null);
        assertFalse(browser.isLogged(first));
        String anonymousId = browser.sessionId;

        browser.login(first, first.getInitialAdminPassword());
        String initialId = browser.sessionId;
        assertNotEquals(anonymousId, initialId);

        browser.changeInitialPassword(first);
        assertNotEquals(initialId, browser.sessionId);

        assertTrue(browser.isLogged(first));
        assertEquals(200, browser.userTypeStatus(first));

        for (String oldId : List.of(anonymousId, initialId)) {
            assertFalse(new Browser(oldId).isLogged(first));
            assertNotEquals(200, new Browser(oldId).userTypeStatus(first));
        }
    }

    @Test
    void logoutEndsTheSessionInEveryLibraryAndKeepsTheLanguage() throws Exception {
        Browser browser = new Browser(null);
        for (SchemaDTO schema : List.of(first, second)) {
            browser.login(schema, schema.getInitialAdminPassword());
            browser.changeInitialPassword(schema);
        }
        assertTrue(browser.isLogged(first));
        assertTrue(browser.isLogged(second));
        assertEquals(200, browser.userTypeStatus(first));

        browser.post(first, "action=session&i18n=es");
        String loggedInId = browser.sessionId;
        assertTrue(browser.post(first, "action=logout").getBoolean("success"));
        assertNotEquals(loggedInId, browser.sessionId);

        for (SchemaDTO schema : List.of(first, second)) {
            assertFalse(browser.isLogged(schema));
            assertNotEquals(200, browser.userTypeStatus(schema));
            assertFalse(new Browser(loggedInId).isLogged(schema));
            assertNotEquals(200, new Browser(loggedInId).userTypeStatus(schema));
        }

        assertEquals("Hasta luego", browser.post(first, "action=logout").getString("message"));
    }

    private class Browser {
        private String sessionId;

        Browser(String sessionId) {
            this.sessionId = sessionId;
        }

        void login(SchemaDTO schema, String password) throws Exception {
            String body = "action=login&username=admin&password=" + encode(password);

            assertTrue(post(schema, body).getBoolean("success"));
        }

        void changeInitialPassword(SchemaDTO schema) throws Exception {
            String body =
                    "action=change_password&current_password=%s&new_password=%s&repeat_password=%s"
                            .formatted(
                                    encode(schema.getInitialAdminPassword()),
                                    encode(PASSWORD),
                                    encode(PASSWORD));

            assertTrue(post(schema, body).getBoolean("success"));
        }

        boolean isLogged(SchemaDTO schema) throws Exception {
            return post(schema, "action=session").getBoolean("logged");
        }

        /** Only Spring Security guards this endpoint. */
        int userTypeStatus(SchemaDTO schema) throws Exception {
            return send(request(schema, "/api/v2/userType/1").GET()).statusCode();
        }

        JSONObject post(SchemaDTO schema, String parameters) throws Exception {
            String body = "controller=json&module=login&" + parameters;

            return new JSONObject(
                    send(request(schema, "/")
                                    .header("Content-Type", "application/x-www-form-urlencoded")
                                    .POST(HttpRequest.BodyPublishers.ofString(body)))
                            .body());
        }

        private HttpRequest.Builder request(SchemaDTO schema, String path) {
            HttpRequest.Builder request =
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                            .header("X-Biblivre-Schema", schema.getSchema());

            return sessionId == null
                    ? request
                    : request.header("Cookie", SESSION_COOKIE + sessionId);
        }

        private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
            HttpResponse<String> response =
                    CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofString());

            response.headers().allValues("Set-Cookie").stream()
                    .filter(cookie -> cookie.startsWith(SESSION_COOKIE))
                    .forEach(
                            cookie ->
                                    sessionId =
                                            cookie.substring(SESSION_COOKIE.length())
                                                    .split(";")[0]);

            return response;
        }

        private static String encode(String value) {
            return URLEncoder.encode(value, StandardCharsets.UTF_8);
        }
    }
}
