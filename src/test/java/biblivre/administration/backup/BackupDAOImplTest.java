package biblivre.administration.backup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;

class BackupDAOImplTest {

    @Test
    void list_skipsARowItCannotRead() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.next()).thenReturn(true, true, false);
        when(rs.getString("schemas"))
                .thenReturn(
                        "{\"gba\":\"no title and subtitle\"}",
                        "{\"gba\":{\"left\":\"Library\",\"right\":\"\"}}");
        when(rs.getString("type")).thenReturn("full");
        when(rs.getString("scope")).thenReturn("single_schema");
        when(rs.getInt("id")).thenReturn(1, 2);

        PreparedStatement statement = mock(PreparedStatement.class);
        when(statement.executeQuery()).thenReturn(rs);
        Connection connection = mock(Connection.class);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        DataSource dataSource = mock(DataSource.class);
        when(dataSource.getConnection()).thenReturn(connection);

        BackupDAOImpl dao = new BackupDAOImpl();
        dao.setDataSource(dataSource);

        assertEquals(List.of(2), dao.list().stream().map(BackupDTO::getId).toList());
    }
}
