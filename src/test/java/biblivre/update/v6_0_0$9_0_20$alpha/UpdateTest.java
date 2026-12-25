package biblivre.update.v6_0_0$9_0_20$alpha;

import static org.junit.jupiter.api.Assertions.assertEquals;

import biblivre.AbstractContainerDatabaseTest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class UpdateTest extends AbstractContainerDatabaseTest {

    @Test
    void reservesTheNamesOfLegacyReportMediaOnly() throws Exception {
        try (Connection connection = openConnection();
                Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS legacy_report_update CASCADE");
            statement.execute("CREATE SCHEMA legacy_report_update");
            statement.execute("SET search_path TO legacy_report_update");
            statement.execute("CREATE TABLE digital_media (id integer, name character varying)");
            // As created by the 8.0.0 global update, which runs before any library's update.
            statement.execute("CREATE SCHEMA IF NOT EXISTS global");
            statement.execute(
                    """
                    CREATE TABLE IF NOT EXISTS global.report (
                        id BIGSERIAL PRIMARY KEY,
                        name TEXT,
                        description TEXT,
                        schema TEXT,
                        digital_media_id BIGINT NOT NULL
                    )
                    """);
            statement.execute(
                    """
                    CREATE TABLE IF NOT EXISTS global.report_fill (
                        id BIGSERIAL PRIMARY KEY,
                        report_id BIGINT NOT NULL REFERENCES global.report (id) ON DELETE CASCADE,
                        digital_media_id INTEGER NOT NULL
                    )
                    """);

            try {
                // A template of another library, and a PDF of it generated in this one.
                statement.execute(
                        "INSERT INTO global.report (id, name, schema, digital_media_id)"
                                + " VALUES (9100, 'Legado', 'other_library', 91)");
                statement.execute(
                        "INSERT INTO global.report_fill (report_id, digital_media_id)"
                                + " VALUES (9100, 92)");
                // A template of this library and its PDF, stored by this version while an earlier
                // run of this update had failed.
                statement.execute(
                        "INSERT INTO global.report (id, name, schema, digital_media_id)"
                                + " VALUES (9101, 'Novo', 'legacy_report_update', 95)");
                statement.execute(
                        "INSERT INTO global.report_fill (report_id, digital_media_id)"
                                + " VALUES (9101, 96)");
                statement.execute(
                        """
                        INSERT INTO digital_media (id, name) VALUES
                            (91, 'report.jrxml'),
                            (92, 'report.pdf'),
                            (93, 'report.pdf'),
                            (91, 'capa.jpg'),
                            (94, 'biblivre-report-fill.pdf'),
                            (95, 'biblivre-report-template.jrxml'),
                            (96, 'biblivre-report-fill.pdf')
                        """);

                new Update().doUpdateScopedBySchema(connection);
                new Update().doUpdateScopedBySchema(connection);

                Map<String, String> names = new LinkedHashMap<>();

                try (ResultSet rs =
                        statement.executeQuery(
                                "SELECT id, name FROM digital_media ORDER BY id, name")) {
                    while (rs.next()) {
                        names.merge(
                                String.valueOf(rs.getInt(1)),
                                rs.getString(2),
                                (a, b) -> a + "," + b);
                    }
                }

                assertEquals(
                        Map.of(
                                "91", "biblivre-report-template-legacy.jrxml,capa.jpg",
                                "92", "biblivre-report-fill-legacy.pdf",
                                // No fill points at it: an upload that happens to share the name.
                                "93", "report.pdf",
                                // Uploaded before the name was reserved.
                                "94", "upload-biblivre-report-fill.pdf",
                                "95", "biblivre-report-template.jrxml",
                                "96", "biblivre-report-fill.pdf"),
                        names);
            } finally {
                statement.execute("DELETE FROM global.report WHERE id IN (9100, 9101)");
                statement.execute("DROP SCHEMA legacy_report_update CASCADE");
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
