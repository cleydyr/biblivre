package biblivre.administration.reports.v2.persistence;

import biblivre.core.AbstractDAO;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.exceptions.DAOException;
import biblivre.digitalmedia.RestrictedMediaRegistry;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import org.springframework.stereotype.Repository;

/**
 * Keeps report templates and generated PDFs off the public media download: generated reports can
 * hold patron data and their media ids are sequential. They are served by the report fill API.
 *
 * <p>Rows without a proper library (from before uploads required one) count as belonging to every
 * library, so their media stay private wherever they were stored.
 */
@Repository
public class ReportMediaRegistry extends AbstractDAO implements RestrictedMediaRegistry {

    @Override
    public boolean isRestricted(int mediaId) {
        String schema = SchemaThreadLocal.get();

        try (Connection connection = datasource.getConnection();
                PreparedStatement pst =
                        connection.prepareStatement(
                                """
                                SELECT EXISTS (
                                    SELECT 1 FROM global.report r
                                    WHERE r.digital_media_id = ?
                                      AND (r.schema = ? OR r.schema IS NULL
                                           OR r.schema IN ('', 'global'))
                                ) OR EXISTS (
                                    SELECT 1 FROM global.report_fill f
                                    JOIN global.report r ON r.id = f.report_id
                                    WHERE f.digital_media_id = ?
                                      AND (r.schema = ? OR r.schema IS NULL
                                           OR r.schema IN ('', 'global'))
                                )
                                """)) {
            pst.setInt(1, mediaId);
            pst.setString(2, schema);
            pst.setInt(3, mediaId);
            pst.setString(4, schema);

            try (ResultSet rs = pst.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        } catch (Exception e) {
            throw new DAOException(e);
        }
    }
}
