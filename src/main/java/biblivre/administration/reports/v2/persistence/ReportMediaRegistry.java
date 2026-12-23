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
 * <p>Templates and PDFs are stored under reserved names, so they are private from the moment they
 * are saved, whether or not a report or fill record points at them: a PDF whose fill could not be
 * recorded, or whose template was deleted meanwhile, stays private.
 *
 * <p>Templates and PDFs stored before the reserved names, under their old names, are private while
 * a report or fill record points at them. Records without a proper library (from before uploads
 * required one) count as belonging to every library, so their media stay private wherever they were
 * stored. Media under any other name are never restricted, even when their id matches such a record
 * from another library.
 */
@Repository
public class ReportMediaRegistry extends AbstractDAO implements RestrictedMediaRegistry {

    /** Name of the media that holds a report template's JRXML. */
    public static final String TEMPLATE_FILE_NAME = "biblivre-report-template.jrxml";

    /** Name of the media that holds a generated report PDF. */
    public static final String FILL_FILE_NAME = "biblivre-report-fill.pdf";

    /** Name report templates had before {@link #TEMPLATE_FILE_NAME}. */
    public static final String LEGACY_TEMPLATE_FILE_NAME = "report.jrxml";

    /** Name generated report PDFs had before {@link #FILL_FILE_NAME}. */
    public static final String LEGACY_FILL_FILE_NAME = "report.pdf";

    private static final String LIBRARY_MATCHES =
            "(r.schema = ? OR r.schema IS NULL OR r.schema IN ('', 'global'))";

    /*
     * Also restricted once no media with this id holds the old name any more: deleting a report
     * renames its legacy media to the reserved names in the transaction that deletes its records,
     * so a download that read the old name before that commit is refused after it. One statement
     * reads both from the same snapshot.
     */
    private static final String MEDIA_GONE =
            " OR NOT EXISTS (SELECT 1 FROM digital_media d WHERE d.id = ? AND d.name = ?)";

    private static final String TEMPLATE_RECORD_QUERY =
            "SELECT EXISTS (SELECT 1 FROM global.report r WHERE r.digital_media_id = ? AND "
                    + LIBRARY_MATCHES
                    + ")"
                    + MEDIA_GONE;

    private static final String FILL_RECORD_QUERY =
            "SELECT EXISTS (SELECT 1 FROM global.report_fill f"
                    + " JOIN global.report r ON r.id = f.report_id"
                    + " WHERE f.digital_media_id = ? AND "
                    + LIBRARY_MATCHES
                    + ")"
                    + MEDIA_GONE;

    @Override
    public boolean isRestricted(int mediaId, String name) {
        if (TEMPLATE_FILE_NAME.equals(name) || FILL_FILE_NAME.equals(name)) {
            return true;
        }

        String query;

        if (LEGACY_TEMPLATE_FILE_NAME.equals(name)) {
            query = TEMPLATE_RECORD_QUERY;
        } else if (LEGACY_FILL_FILE_NAME.equals(name)) {
            query = FILL_RECORD_QUERY;
        } else {
            return false;
        }

        try (Connection connection = datasource.getConnection();
                PreparedStatement pst = connection.prepareStatement(query)) {
            pst.setInt(1, mediaId);
            pst.setString(2, SchemaThreadLocal.get());
            pst.setInt(3, mediaId);
            pst.setString(4, name);

            try (ResultSet rs = pst.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        } catch (Exception e) {
            throw new DAOException(e);
        }
    }
}
