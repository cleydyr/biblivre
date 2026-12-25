package biblivre.update.v6_0_0$9_0_18$alpha;

import static org.junit.jupiter.api.Assertions.assertEquals;

import biblivre.AbstractContainerDatabaseTest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class UpdateTest extends AbstractContainerDatabaseTest {

    @Test
    void onlyLoginOneIsAdminOfALibrary() throws Exception {
        try (Connection connection = openConnectionWithTwoLogins()) {
            new Update().doUpdateScopedBySchema(connection);

            assertEquals(List.of(1), admins(connection));
        }
    }

    @Test
    void everyExistingGlobalLoginIsAdmin() throws Exception {
        try (Connection connection = openConnectionWithTwoLogins()) {
            new Update().doUpdate(connection);

            assertEquals(List.of(1, 2), admins(connection));
        }
    }

    private static Connection openConnectionWithTwoLogins() throws SQLException {
        Connection connection =
                DriverManager.getConnection(
                        postgreSQLContainer.getJdbcUrl(),
                        postgreSQLContainer.getUsername(),
                        postgreSQLContainer.getPassword());

        try (Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS admin_update CASCADE");
            statement.execute("CREATE SCHEMA admin_update");
            statement.execute("SET search_path TO admin_update");
            statement.execute("CREATE TABLE logins (id integer)");
            statement.execute("INSERT INTO logins VALUES (1), (2)");
        }

        return connection;
    }

    private static List<Integer> admins(Connection connection) throws SQLException {
        List<Integer> ids = new ArrayList<>();

        try (Statement statement = connection.createStatement();
                ResultSet rs =
                        statement.executeQuery("SELECT id FROM logins WHERE admin ORDER BY id")) {
            while (rs.next()) {
                ids.add(rs.getInt(1));
            }
        }

        return ids;
    }
}
