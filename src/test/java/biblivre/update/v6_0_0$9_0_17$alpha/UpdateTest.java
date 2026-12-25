package biblivre.update.v6_0_0$9_0_17$alpha;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import biblivre.AbstractContainerDatabaseTest;
import biblivre.core.utils.TextUtils;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import org.junit.jupiter.api.Test;

class UpdateTest extends AbstractContainerDatabaseTest {

    @Test
    void wrapsOnlyUnsaltedPasswords() throws Exception {
        String sha = TextUtils.encodePasswordSHA("secret");

        try (Connection connection =
                        DriverManager.getConnection(
                                postgreSQLContainer.getJdbcUrl(),
                                postgreSQLContainer.getUsername(),
                                postgreSQLContainer.getPassword());
                Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS legacy_password_update CASCADE");
            statement.execute("CREATE SCHEMA legacy_password_update");
            statement.execute("SET search_path TO legacy_password_update");
            statement.execute(
                    "CREATE TABLE logins (id integer, password text, password_salt bytea,"
                            + " salted_password bytea)");
            statement.execute("INSERT INTO logins VALUES (1, '" + sha + "', NULL, NULL)");
            statement.execute("INSERT INTO logins VALUES (2, NULL, '\\x01', '\\x02')");
            statement.execute("INSERT INTO logins VALUES (3, NULL, NULL, NULL)");

            new Update().doUpdateScopedBySchema(connection);
            // Running twice must not wrap a hash again.
            new Update().doUpdateScopedBySchema(connection);

            try (ResultSet rs = statement.executeQuery("SELECT * FROM logins ORDER BY id")) {
                assertTrue(rs.next());
                assertNull(rs.getString("password"));
                assertTrue(rs.getBoolean("legacy_password"));
                assertArrayEquals(
                        TextUtils.encodeSaltedPassword(sha, rs.getBytes("password_salt")),
                        rs.getBytes("salted_password"));

                assertTrue(rs.next());
                assertFalse(rs.getBoolean("legacy_password"));
                assertArrayEquals(new byte[] {2}, rs.getBytes("salted_password"));

                assertTrue(rs.next());
                assertEquals(3, rs.getInt("id"));
                assertNull(rs.getBytes("password_salt"));
            }
        }
    }
}
