package biblivre;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import biblivre.core.SchemaThreadLocal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SchemaAwareDatasourceDecoratorTest {

    private DataSource dataSource;
    private Connection connection;
    private Statement statement;
    private SchemaAwareDatasourceDecorator decorator;

    @BeforeEach
    void setUp() throws SQLException {
        dataSource = mock(DataSource.class);
        connection = mock(Connection.class);
        statement = mock(Statement.class);

        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);

        decorator = new SchemaAwareDatasourceDecorator(dataSource);
    }

    @AfterEach
    void tearDown() {
        SchemaThreadLocal.remove();
    }

    @ParameterizedTest
    @ValueSource(strings = {"global", "single", "public", "bib4template", "lib_01", "Lib"})
    void quotesLegitimateSchemas(String schema) throws SQLException {
        SchemaThreadLocal.setSchema(schema);

        assertThat(decorator.getConnection()).isSameAs(connection);

        verify(statement).execute("SET search_path = \"" + schema + "\", public, pg_catalog");
        verify(statement).close();
        verify(connection, never()).close();
    }

    @Test
    void leavesSearchPathAloneWithoutSchema() throws SQLException {
        assertThat(decorator.getConnection()).isSameAs(connection);

        verifyNoInteractions(statement);
    }

    @Test
    void keepsSingleQuotesAndSemicolonsInsideTheIdentifier() throws SQLException {
        SchemaThreadLocal.setSchema("x', public; DROP TABLE logins; --");

        decorator.getConnection();

        verify(statement)
                .execute(
                        "SET search_path = \"x', public; DROP TABLE logins; --\", public,"
                                + " pg_catalog");
    }

    @Test
    void doublesDoubleQuotesSoTheIdentifierCannotEnd() throws SQLException {
        SchemaThreadLocal.setSchema("x\"; DROP TABLE logins; --");

        decorator.getConnection();

        verify(statement)
                .execute("SET search_path = \"x\"\"; DROP TABLE logins; --\", public, pg_catalog");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "lib\u0000", "lib\n; DROP TABLE logins", "lib\r"})
    void rejectsSchemasThatCannotBeIdentifiersAndReleasesTheConnection(String schema)
            throws SQLException {
        SchemaThreadLocal.setSchema(schema);

        assertThatThrownBy(decorator::getConnection).isInstanceOf(IllegalArgumentException.class);

        verify(statement, never()).execute(org.mockito.ArgumentMatchers.anyString());
        verify(connection).close();
    }

    @Test
    void releasesTheConnectionWhenSettingTheSearchPathFails() throws SQLException {
        SchemaThreadLocal.setSchema("lib");
        SQLException failure = new SQLException("boom");
        when(statement.execute(org.mockito.ArgumentMatchers.anyString())).thenThrow(failure);

        assertThatThrownBy(decorator::getConnection).isSameAs(failure);

        verify(connection).close();
    }

    @Test
    void quoteIdentifierEscapesEveryDoubleQuote() {
        assertThat(SchemaAwareDatasourceDecorator.quoteIdentifier("a\"\"b"))
                .isEqualTo("\"a\"\"\"\"b\"");
        assertThat(SchemaAwareDatasourceDecorator.quoteIdentifier("\"")).isEqualTo("\"\"\"\"");
    }

    @Test
    void quoteIdentifierRejectsNull() {
        assertThatThrownBy(() -> SchemaAwareDatasourceDecorator.quoteIdentifier(null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
