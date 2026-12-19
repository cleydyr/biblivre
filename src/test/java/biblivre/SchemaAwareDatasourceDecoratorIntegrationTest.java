package biblivre;

import static org.assertj.core.api.Assertions.assertThat;

import biblivre.core.SchemaThreadLocal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

/** Runs the quoted {@code SET search_path} against a real PostgreSQL server. */
class SchemaAwareDatasourceDecoratorIntegrationTest extends AbstractContainerDatabaseTest {

    private PGSimpleDataSource rawDataSource;
    private SchemaAwareDatasourceDecorator decorator;

    @BeforeEach
    void setUp() throws SQLException {
        rawDataSource = new PGSimpleDataSource();
        rawDataSource.setUrl(postgreSQLContainer.getJdbcUrl());
        rawDataSource.setUser(postgreSQLContainer.getUsername());
        rawDataSource.setPassword(postgreSQLContainer.getPassword());

        decorator = new SchemaAwareDatasourceDecorator(rawDataSource);

        execute(
                """
                DROP TABLE IF EXISTS public.search_path_injected;
                CREATE SCHEMA IF NOT EXISTS search_path_lib;
                CREATE SCHEMA IF NOT EXISTS "search_path""quoted";
                """);
    }

    @AfterEach
    void tearDown() throws SQLException {
        SchemaThreadLocal.remove();

        execute(
                """
                DROP TABLE IF EXISTS public.search_path_injected;
                DROP SCHEMA IF EXISTS search_path_lib;
                DROP SCHEMA IF EXISTS "search_path""quoted";
                """);
    }

    @Test
    void setsTheSearchPathToALegitimateSchema() throws SQLException {
        assertThat(currentSchemaFor("search_path_lib")).isEqualTo("search_path_lib");
    }

    @Test
    void handlesSchemaNamesHoldingDoubleQuotes() throws SQLException {
        assertThat(currentSchemaFor("search_path\"quoted")).isEqualTo("search_path\"quoted");
    }

    @Test
    void singleQuoteInjectionDoesNotRun() throws SQLException {
        String payload = "x'; CREATE TABLE public.search_path_injected (id int); --";

        currentSchemaFor(payload);

        assertThat(tableExists("search_path_injected")).isFalse();
    }

    @Test
    void doubleQuoteInjectionDoesNotRun() throws SQLException {
        String payload = "x\"; CREATE TABLE public.search_path_injected (id int); --";

        currentSchemaFor(payload);

        assertThat(tableExists("search_path_injected")).isFalse();
    }

    private String currentSchemaFor(String schema) throws SQLException {
        return SchemaThreadLocal.withSchema(
                schema,
                () -> {
                    try (Connection connection = decorator.getConnection();
                            Statement statement = connection.createStatement();
                            ResultSet rs = statement.executeQuery("SELECT current_schema()")) {
                        rs.next();
                        return rs.getString(1);
                    }
                });
    }

    private boolean tableExists(String table) throws SQLException {
        try (Connection connection = rawDataSource.getConnection();
                Statement statement = connection.createStatement();
                ResultSet rs =
                        statement.executeQuery(
                                "SELECT to_regclass('public." + table + "') IS NOT NULL")) {
            rs.next();
            return rs.getBoolean(1);
        }
    }

    private void execute(String sql) throws SQLException {
        try (Connection connection = rawDataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
