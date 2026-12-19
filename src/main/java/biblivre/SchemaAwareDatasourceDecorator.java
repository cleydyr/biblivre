/*
 * ******************************************************************************
 *  * Este arquivo é parte do Biblivre5.
 *  *
 *  * Biblivre5 é um software livre; você pode redistribuí-lo e/ou
 *  * modificá-lo dentro dos termos da Licença Pública Geral GNU como
 *  * publicada pela Fundação do Software Livre (FSF); na versão 3 da
 *  * Licença, ou (caso queira) qualquer versão posterior.
 *  *
 *  * Este programa é distribuído na esperança de que possa ser  útil,
 *  * mas SEM NENHUMA GARANTIA; nem mesmo a garantia implícita de
 *  * MERCANTIBILIDADE OU ADEQUAÇÃO PARA UM FIM PARTICULAR. Veja a
 *  * Licença Pública Geral GNU para maiores detalhes.
 *  *
 *  * Você deve ter recebido uma cópia da Licença Pública Geral GNU junto
 *  * com este programa, Se não, veja em <http://www.gnu.org/licenses/>.
 *  *
 *  * @author Cleydyr de Albuquerque <cleydyr@biblivre.cloud>
 *  *****************************************************************************
 */

package biblivre;

import biblivre.core.SchemaThreadLocal;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import javax.sql.DataSource;

public class SchemaAwareDatasourceDecorator implements DataSource {
    private final DataSource datasource;

    /** Same effect as {@code SET search_path}, but takes the value as a bind parameter. */
    static final String SET_SEARCH_PATH = "SELECT set_config('search_path', ?, false)";

    public SchemaAwareDatasourceDecorator(DataSource datasource) {
        this.datasource = datasource;
    }

    @Override
    public Connection getConnection() throws SQLException {
        Connection connection = datasource.getConnection();

        setSearchPath(connection);

        return connection;
    }

    private static void setSearchPath(Connection connection) throws SQLException {
        String schema = SchemaThreadLocal.get();

        if (schema == null) {
            return;
        }

        // A connection that failed here is closed so it goes back to the pool instead of leaking.
        try (PreparedStatement statement = connection.prepareStatement(SET_SEARCH_PATH)) {
            statement.setString(1, searchPathValue(schema));
            statement.execute();
        } catch (SQLException | RuntimeException e) {
            connection.close();

            throw e;
        }
    }

    /**
     * Builds the {@code search_path} value for {@code schema}: the schema as a quoted identifier,
     * followed by {@code public} and {@code pg_catalog}.
     *
     * <p>The value goes to {@code set_config} as a bind parameter, so the SQL text never holds the
     * schema; quoting keeps a comma or space inside the name from adding entries to the path.
     *
     * @throws IllegalArgumentException if {@code schema} cannot be a PostgreSQL identifier
     */
    static String searchPathValue(String schema) {
        return quoteIdentifier(schema) + ", public, pg_catalog";
    }

    /**
     * Quotes {@code identifier} as a PostgreSQL identifier: wraps it in double quotes and doubles
     * any double quote inside it, so the value can never end the identifier.
     *
     * @throws IllegalArgumentException if {@code identifier} is blank or holds a NUL or other
     *     control character, which PostgreSQL identifiers cannot hold
     */
    static String quoteIdentifier(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            throw new IllegalArgumentException("Schema name must not be blank");
        }

        if (identifier.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Schema name must not hold control characters");
        }

        return '"' + identifier.replace("\"", "\"\"") + '"';
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        Connection connection = datasource.getConnection(username, password);

        setSearchPath(connection);

        return connection;
    }

    @Override
    public <T> T unwrap(Class<T> iface) throws SQLException {
        return datasource.unwrap(iface);
    }

    @Override
    public boolean isWrapperFor(Class<?> iface) throws SQLException {
        return datasource.isWrapperFor(iface);
    }

    @Override
    public PrintWriter getLogWriter() throws SQLException {
        return datasource.getLogWriter();
    }

    @Override
    public void setLogWriter(PrintWriter out) throws SQLException {
        datasource.setLogWriter(out);
    }

    @Override
    public void setLoginTimeout(int seconds) throws SQLException {
        datasource.setLoginTimeout(seconds);
    }

    @Override
    public int getLoginTimeout() throws SQLException {
        return datasource.getLoginTimeout();
    }

    @Override
    public java.util.logging.Logger getParentLogger() throws SQLFeatureNotSupportedException {
        return datasource.getParentLogger();
    }
}
