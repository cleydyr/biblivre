package biblivre.update.v6_0_0$9_0_18$alpha;

import biblivre.update.UpdateService;
import biblivre.update.exception.UpdateException;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import org.springframework.stereotype.Component;

/**
 * Stores who is an administrator. Until now login 1 of each library, and every login of the global
 * schema, were administrators by definition; they keep that role, which can now be revoked.
 */
@Component
public class Update implements UpdateService {

    @Override
    public void doUpdate(Connection connection) {
        execute(connection, ADD_ADMIN_COLUMN_SQL, "UPDATE logins SET admin = true");
    }

    @Override
    public void doUpdateScopedBySchema(Connection connection) {
        execute(connection, ADD_ADMIN_COLUMN_SQL, "UPDATE logins SET admin = true WHERE id = 1");
    }

    private static void execute(Connection connection, String... commands) {
        try (Statement statement = connection.createStatement()) {
            for (String command : commands) {
                statement.executeUpdate(command);
            }
        } catch (SQLException sqlException) {
            throw new UpdateException("can't add admin column to logins table", sqlException);
        }
    }

    private static final String ADD_ADMIN_COLUMN_SQL =
            "ALTER TABLE logins ADD COLUMN IF NOT EXISTS admin boolean NOT NULL DEFAULT false";
}
