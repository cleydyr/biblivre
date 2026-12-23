package biblivre.administration.permissions;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import biblivre.AbstractContainerDatabaseTest;
import biblivre.TestDatasourceConfiguration;
import biblivre.circulation.user.UserDTO;
import biblivre.core.ExtendedRequest;
import biblivre.core.ExtendedResponse;
import biblivre.core.HandlerContext;
import biblivre.core.HandlerContextThreadLocal;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.utils.TextUtils;
import biblivre.login.LoginBO;
import biblivre.login.LoginDTO;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers
@Import({TestDatasourceConfiguration.class})
@ActiveProfiles("test")
class PermissionsHandlerTest extends AbstractContainerDatabaseTest {
    private static final String LOGIN = "permissions-handler-test";
    private static final String PASSWORD = "original-password";
    private static final int USER_ID = 987_654;
    private static final int LOGGED_USER_ID = 1;

    @Autowired private Handler handler;

    @Autowired private LoginBO loginBO;

    @Autowired private DataSource dataSource;

    private int loginId;

    @BeforeEach
    void setUp() throws SQLException {
        SchemaThreadLocal.setSchema("single");
        HandlerContextThreadLocal.setHandlerContext(new HandlerContext());

        execute(
                "INSERT INTO users (id, name, type, status) VALUES (?, 'Test', 1, 'active')",
                USER_ID);

        UserDTO user = new UserDTO();
        user.setId(USER_ID);

        byte[] salt = TextUtils.generatePasswordSalt();

        LoginDTO login = new LoginDTO();
        login.setLogin(LOGIN);
        login.setCreatedBy(LOGGED_USER_ID);
        login.setPasswordSalt(salt);
        login.setSaltedPassword(TextUtils.encodeSaltedPassword(PASSWORD, salt));

        assertTrue(loginBO.save(login, user));

        loginId = login.getId();
    }

    @AfterEach
    void tearDown() throws SQLException {
        execute("DELETE FROM users WHERE id = ?", USER_ID);
        execute("DELETE FROM logins WHERE login = ?", LOGIN);
        HandlerContextThreadLocal.remove();
        SchemaThreadLocal.remove();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void save_withBlankPassword_updatesEmployeeAndKeepsPassword(String blank) throws SQLException {
        LoginRow before = loginRow();

        save(blank);

        LoginRow after = loginRow();

        assertTrue(after.employee());
        assertEquals(LOGGED_USER_ID, after.modifiedBy());
        assertArrayEquals(before.salt(), after.salt());
        assertArrayEquals(before.saltedPassword(), after.saltedPassword());
        assertNotNull(loginBO.login(LOGIN, PASSWORD));
        assertEquals(
                "administration.permission.success.permissions_saved",
                handler.getMessage().getText());
    }

    @Test
    void save_withBlankPassword_keepsLegacyPassword() throws SQLException {
        // How the 6.0.0-9.0.17 update stores a password that was an unsalted SHA-1 hash.
        byte[] salt = TextUtils.generatePasswordSalt();

        execute(
                "UPDATE logins SET password = null, password_salt = ?, salted_password = ?,"
                        + " legacy_password = true WHERE id = ?",
                salt,
                TextUtils.encodeSaltedPassword(TextUtils.encodePasswordSHA(PASSWORD), salt),
                loginId);

        LoginRow before = loginRow();

        save("");

        LoginRow after = loginRow();

        assertTrue(after.employee());
        assertTrue(after.legacyPassword());
        assertArrayEquals(before.salt(), after.salt());
        assertArrayEquals(before.saltedPassword(), after.saltedPassword());
        assertNotNull(loginBO.login(LOGIN, PASSWORD));
    }

    @Test
    void save_withPassword_changesPassword() throws SQLException {
        save("new-password");

        assertTrue(loginRow().employee());
        assertNull(loginBO.login(LOGIN, PASSWORD));
        assertNotNull(loginBO.login(LOGIN, "new-password"));
        assertEquals(
                "administration.permission.success.password_saved", handler.getMessage().getText());
    }

    private void save(String password) {
        ExtendedRequest request = mock(ExtendedRequest.class);

        when(request.getInteger("user_id")).thenReturn(USER_ID);
        when(request.getString("new_login")).thenReturn("");
        when(request.getString("new_password")).thenReturn(password);
        when(request.getBoolean("employee", false)).thenReturn(true);
        when(request.getLoggedUserId()).thenReturn(LOGGED_USER_ID);

        handler.save(request, mock(ExtendedResponse.class));
    }

    private LoginRow loginRow() throws SQLException {
        try (Connection con = dataSource.getConnection();
                PreparedStatement pst =
                        con.prepareStatement(
                                "SELECT employee, modified_by, legacy_password, password_salt,"
                                        + " salted_password FROM logins WHERE id = ?")) {
            pst.setInt(1, loginId);

            try (ResultSet rs = pst.executeQuery()) {
                assertTrue(rs.next());

                return new LoginRow(
                        rs.getBoolean("employee"),
                        rs.getInt("modified_by"),
                        rs.getBoolean("legacy_password"),
                        rs.getBytes("password_salt"),
                        rs.getBytes("salted_password"));
            }
        }
    }

    private void execute(String sql, Object... parameters) throws SQLException {
        try (Connection con = dataSource.getConnection();
                PreparedStatement pst = con.prepareStatement(sql)) {
            for (int i = 0; i < parameters.length; i++) {
                pst.setObject(i + 1, parameters[i]);
            }

            pst.executeUpdate();
        }
    }

    private record LoginRow(
            boolean employee,
            int modifiedBy,
            boolean legacyPassword,
            byte[] salt,
            byte[] saltedPassword) {}
}
