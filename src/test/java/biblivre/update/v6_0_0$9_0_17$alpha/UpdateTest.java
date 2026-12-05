package biblivre.update.v6_0_0$9_0_17$alpha;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import biblivre.AbstractContainerDatabaseTest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.Test;

class UpdateTest extends AbstractContainerDatabaseTest {

    @Test
    void insertsBrasiliaTimeZoneWithoutOverwritingACustomValue() throws Exception {
        String schema = "report_timezone_update";
        String quotedSchema = "\"" + schema + "\"";

        try (Connection connection = openConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS " + quotedSchema + " CASCADE");
            statement.execute("CREATE SCHEMA " + quotedSchema);
            statement.execute("SET search_path TO " + quotedSchema);
            statement.execute(
                    """
                    CREATE TABLE configurations (
                        key varchar PRIMARY KEY,
                        value varchar NOT NULL,
                        type varchar NOT NULL DEFAULT 'string',
                        required boolean NOT NULL DEFAULT false
                    )
                    """);

            Update.insertTimezoneConfiguration(connection);

            try (ResultSet resultSet =
                    statement.executeQuery(
                            "SELECT value, type, required FROM configurations"
                                    + " WHERE key = 'general.timezone'")) {
                assertTrue(resultSet.next());
                assertEquals("America/Sao_Paulo", resultSet.getString("value"));
                assertEquals("string", resultSet.getString("type"));
                assertTrue(resultSet.getBoolean("required"));
            }

            statement.execute(
                    "UPDATE configurations SET value = 'America/Manaus'"
                            + " WHERE key = 'general.timezone'");
            Update.insertTimezoneConfiguration(connection);

            try (ResultSet resultSet =
                    statement.executeQuery(
                            "SELECT value FROM configurations WHERE key = 'general.timezone'")) {
                assertTrue(resultSet.next());
                assertEquals("America/Manaus", resultSet.getString("value"));
            }
        } finally {
            try (Connection connection = openConnection();
                    Statement statement = connection.createStatement()) {
                statement.execute("DROP SCHEMA IF EXISTS " + quotedSchema + " CASCADE");
            }
        }
    }

    private static Connection openConnection() throws SQLException {
        return DriverManager.getConnection(
                postgreSQLContainer.getJdbcUrl(),
                postgreSQLContainer.getUsername(),
                postgreSQLContainer.getPassword());
    }
}
