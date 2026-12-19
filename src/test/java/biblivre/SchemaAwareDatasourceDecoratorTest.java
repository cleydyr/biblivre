package biblivre;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import biblivre.core.SchemaThreadLocal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

class SchemaAwareDatasourceDecoratorTest {

    @AfterEach
    void tearDown() {
        SchemaThreadLocal.remove();
    }

    @ParameterizedTest
    @ValueSource(strings = {"global", "single", "public", "mylibrary", "Orphan_User_Types"})
    void setsQuotedSearchPathForValidSchemas(String schema) throws Exception {
        SchemaThreadLocal.setSchema(schema);
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);

        Connection returned = new SchemaAwareDatasourceDecorator(dataSource).getConnection();

        assertSame(connection, returned);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(statement).execute(sql.capture());
        assertEquals("SET search_path = \"" + schema + "\", public, pg_catalog", sql.getValue());
        verify(connection, never()).close();
    }

    @Test
    void skipsSearchPathWhenNoSchemaIsBound() throws Exception {
        SchemaThreadLocal.remove();
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        when(dataSource.getConnection()).thenReturn(connection);

        Connection returned = new SchemaAwareDatasourceDecorator(dataSource).getConnection();

        assertSame(connection, returned);
        verify(connection, never()).createStatement();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "foo'; DROP TABLE users; --",
                "foo\"; SELECT 1; --",
                "library; DROP SCHEMA public CASCADE",
                "foo bar"
            })
    void rejectsDangerousSchemaNamesWithoutExecutingSql(String schema) throws Exception {
        SchemaThreadLocal.setSchema(schema);
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);

        assertThrows(
                SQLException.class,
                () -> new SchemaAwareDatasourceDecorator(dataSource).getConnection());

        verify(connection, never()).createStatement();
        verify(statement, never()).execute(anyString());
        verify(connection).close();
    }

    @Test
    void setsQuotedSearchPathWhenConnectingWithCredentials() throws Exception {
        SchemaThreadLocal.setSchema("single");
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);
        when(dataSource.getConnection("biblivre", "secret")).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);

        new SchemaAwareDatasourceDecorator(dataSource).getConnection("biblivre", "secret");

        verify(statement).execute("SET search_path = \"single\", public, pg_catalog");
    }
}
