package biblivre.update.v6_0_0$9_0_17$alpha;

import biblivre.core.utils.TextUtils;
import biblivre.update.UpdateService;
import biblivre.update.exception.UpdateException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.springframework.stereotype.Component;

/**
 * Replaces every unsalted SHA-1 password hash with a salted PBKDF2 of that hash. The passwords keep
 * working, and the <code>legacy_password</code> column tells the login to apply SHA-1 first.
 */
@Component
public class Update implements UpdateService {

    @Override
    public void doUpdate(Connection connection) {
        wrapLegacyPasswords(connection);
    }

    @Override
    public void doUpdateScopedBySchema(Connection connection) {
        wrapLegacyPasswords(connection);
    }

    private void wrapLegacyPasswords(Connection connection) {
        try (Statement ddl = connection.createStatement()) {
            ddl.executeUpdate(ADD_LEGACY_PASSWORD_COLUMN_SQL);

            try (PreparedStatement select = connection.prepareStatement(SELECT_LEGACY_SQL);
                    PreparedStatement update = connection.prepareStatement(WRAP_LEGACY_SQL);
                    ResultSet rs = select.executeQuery()) {
                while (rs.next()) {
                    byte[] salt = TextUtils.generatePasswordSalt();

                    update.setBytes(1, salt);
                    update.setBytes(
                            2, TextUtils.encodeSaltedPassword(rs.getString("password"), salt));
                    update.setInt(3, rs.getInt("id"));
                    update.addBatch();
                }

                update.executeBatch();
            }
        } catch (SQLException sqlException) {
            throw new UpdateException("can't wrap legacy passwords", sqlException);
        }
    }

    private static final String ADD_LEGACY_PASSWORD_COLUMN_SQL =
            "ALTER TABLE logins ADD COLUMN IF NOT EXISTS legacy_password boolean NOT NULL DEFAULT"
                    + " false";

    private static final String SELECT_LEGACY_SQL =
            "SELECT id, password FROM logins WHERE password_salt IS NULL AND password <> ''";

    private static final String WRAP_LEGACY_SQL =
            """
            UPDATE logins SET password_salt = ?, salted_password = ?, password = NULL,
                legacy_password = true
            WHERE id = ?""";
}
