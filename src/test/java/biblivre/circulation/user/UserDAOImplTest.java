package biblivre.circulation.user;

import static org.junit.jupiter.api.Assertions.assertEquals;

import biblivre.AbstractContainerDatabaseTest;
import biblivre.TestDatasourceConfiguration;
import biblivre.core.DTOCollection;
import biblivre.core.SchemaThreadLocal;
import java.sql.Connection;
import java.sql.Statement;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * General user search treats a numeric query as {@code users.id} only when the value fits in that
 * integer column. The query from cloud issue 39 is an 11-digit string that overflowed {@link
 * Integer#parseInt}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers
@Import({TestDatasourceConfiguration.class})
@ActiveProfiles("test")
class UserDAOImplTest extends AbstractContainerDatabaseTest {
    private static final int NAMED_USER_ID = 2_000_000_002;
    private static final String OVERFLOWING_NUMERIC_QUERY = "81991015621";

    @Autowired DataSource dataSource;
    @Autowired UserDAOImpl userDAO;

    @BeforeEach
    void setUp() throws Exception {
        SchemaThreadLocal.setSchema("single");

        execute(
                ("INSERT INTO users (id, name, status, name_ascii) "
                                + "VALUES (%d, '%s', 'active', '%s')")
                        .formatted(
                                NAMED_USER_ID,
                                OVERFLOWING_NUMERIC_QUERY,
                                OVERFLOWING_NUMERIC_QUERY));
    }

    @AfterEach
    void tearDown() throws Exception {
        execute("DELETE FROM users WHERE id = %d".formatted(NAMED_USER_ID));
    }

    @Test
    void search_numericQueryPastIntegerRangeMatchesTheName() throws Exception {
        DTOCollection<UserDTO> users = userDAO.search(query(OVERFLOWING_NUMERIC_QUERY), 10, 0);

        assertEquals(1, users.size());
        assertEquals(NAMED_USER_ID, users.iterator().next().getId());
    }

    @Test
    void search_numericQueryWithinIntegerRangeMatchesTheUserId() throws Exception {
        DTOCollection<UserDTO> users =
                userDAO.search(query(Integer.toString(NAMED_USER_ID)), 10, 0);

        assertEquals(1, users.size());
        UserDTO user = users.iterator().next();
        assertEquals(NAMED_USER_ID, user.getId());
        assertEquals(OVERFLOWING_NUMERIC_QUERY, user.getName());
    }

    private static UserSearchDTO query(String query) {
        UserSearchDTO userSearch = new UserSearchDTO();
        userSearch.setQuery(query);
        return userSearch;
    }

    private void execute(String... statements) throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            for (String sql : statements) {
                statement.execute(sql);
            }
        }
    }
}
