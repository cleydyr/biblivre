package biblivre.administration.reports.v2.persistence;

import biblivre.administration.reports.v2.exception.ReportException;
import biblivre.core.AbstractDAO;
import biblivre.core.exceptions.DAOException;
import biblivre.digitalmedia.RestrictedMediaRegistry;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Set;
import org.springframework.stereotype.Repository;

/**
 * Keeps report templates and generated PDFs off the public media download: generated reports can
 * hold patron data and their media ids are sequential. They are served by the report fill API.
 *
 * <p>Templates and PDFs are stored under reserved names, so they are private from the moment they
 * are saved, whether or not a report or fill record points at them: a PDF whose fill could not be
 * recorded, or whose template was deleted meanwhile, stays private.
 *
 * <p>Templates and PDFs stored before the reserved names are renamed by an update to reserved names
 * of their own, which are private too. Any left under their old names are private while any report
 * or fill record points at their id, whatever library the record names: before reports were scoped
 * to libraries, a report could be filled from any library, so its PDF may sit in another one. Media
 * under any other name are never restricted.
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

    /**
     * Reserved name given to a template stored under {@link #LEGACY_TEMPLATE_FILE_NAME}, by the
     * upgrade or when its report is deleted. Its own name, so that it is never taken for a file
     * this version stored: which library holds such a file is not known for sure.
     */
    public static final String RESERVED_LEGACY_TEMPLATE_FILE_NAME =
            "biblivre-report-template-legacy.jrxml";

    /**
     * Reserved name given to a PDF stored under {@link #LEGACY_FILL_FILE_NAME}, by the upgrade or
     * when its report is deleted. Before reports were scoped to libraries, a PDF could be generated
     * in another library than its report's, and an unrelated upload may share its name and id, so
     * such files are kept private and never deleted by the application.
     */
    public static final String RESERVED_LEGACY_FILL_FILE_NAME = "biblivre-report-fill-legacy.pdf";

    private static final Set<String> RESERVED_NAMES =
            Set.of(
                    TEMPLATE_FILE_NAME,
                    FILL_FILE_NAME,
                    RESERVED_LEGACY_TEMPLATE_FILE_NAME,
                    RESERVED_LEGACY_FILL_FILE_NAME);

    /*
     * Also restricted once no media with this id holds the old name any more: deleting a report
     * renames its legacy media to reserved names in the transaction that deletes its records,
     * so a download that read the old name before that commit is refused after it. One statement
     * reads both from the same snapshot.
     */
    private static final String MEDIA_GONE =
            " OR NOT EXISTS (SELECT 1 FROM digital_media d WHERE d.id = ? AND d.name = ?)";

    private static final String TEMPLATE_RECORD_QUERY =
            "SELECT EXISTS (SELECT 1 FROM global.report r WHERE r.digital_media_id = ?)"
                    + MEDIA_GONE;

    private static final String FILL_RECORD_QUERY =
            "SELECT EXISTS (SELECT 1 FROM global.report_fill f WHERE f.digital_media_id = ?)"
                    + MEDIA_GONE;

    @Override
    public boolean isReservedName(String name) {
        return RESERVED_NAMES.contains(name);
    }

    /** The library update that makes files under the reserved names report files only. */
    static final String RESERVED_NAMES_VERSION =
            biblivre.update.v6_0_0$9_0_20$alpha.Update.class
                    .getPackageName()
                    .substring("biblivre.update.".length());

    /**
     * Refuses to store report files in the current library until its update to this version has
     * finished. That update gives ordinary uploads under the reserved names a prefix that takes
     * them off this registry; if it failed, it runs again at the next start, and a report file
     * stored meanwhile, then left without a record, would be taken for such an upload.
     */
    public void requireReservedNames() throws ReportException {
        boolean installed;

        try (Connection connection = datasource.getConnection();
                PreparedStatement pst =
                        connection.prepareStatement(
                                "SELECT EXISTS (SELECT 1 FROM versions WHERE installed_versions = ?)")) {
            pst.setString(1, RESERVED_NAMES_VERSION);

            try (ResultSet rs = pst.executeQuery()) {
                rs.next();
                installed = rs.getBoolean(1);
            }
        } catch (Exception e) {
            throw new DAOException(e);
        }

        if (!installed) {
            throw new ReportException(
                    "A atualização desta biblioteca não foi concluída. Os relatórios ficam"
                            + " indisponíveis até que ela seja concluída; consulte o log do"
                            + " servidor.");
        }
    }

    @Override
    public boolean isRestricted(int mediaId, String name) {
        if (RESERVED_NAMES.contains(name)) {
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
            pst.setInt(2, mediaId);
            pst.setString(3, name);

            try (ResultSet rs = pst.executeQuery()) {
                return rs.next() && rs.getBoolean(1);
            }
        } catch (Exception e) {
            throw new DAOException(e);
        }
    }
}
