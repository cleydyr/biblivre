package biblivre.update.v6_0_0$9_0_20$alpha;

import biblivre.administration.reports.v2.persistence.ReportMediaRegistry;
import biblivre.digitalmedia.DigitalMediaBO;
import biblivre.update.UpdateService;
import biblivre.update.exception.UpdateException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import org.springframework.stereotype.Component;

/**
 * Gives the library's report templates and generated PDFs stored under their old names reserved
 * names of their own, which keep them off the public media download with or without a report
 * record. The application never deletes files under these names.
 *
 * <p>Before report media were scoped to libraries, a report could be filled from any library, so a
 * PDF may sit in a library other than its template's. Every library's media are matched against
 * every report and fill record, not only its own.
 */
@Component
public class Update implements UpdateService {

    static final String RESERVE_LEGACY_REPORT_MEDIA =
            """
            UPDATE digital_media
            SET name = CASE name WHEN ? THEN ? ELSE ? END
            WHERE (name = ? AND id IN (SELECT digital_media_id FROM global.report))
               OR (name = ? AND id IN (SELECT digital_media_id FROM global.report_fill))
            """;

    /**
     * Before this version Biblivre stored no media under the reserved names, so files already named
     * so are ordinary uploads. They get the prefix such uploads get from now on, so that a file
     * under the names reports are stored with is always one the reports feature stored. The
     * reserved names for legacy files are left alone: such files are kept private and never
     * deleted, and this step must not undo the renaming below if it runs again.
     *
     * <p>If this update fails, it runs again at the next start, and reports may have been stored
     * under these names meanwhile. A file that a record of one of this library's reports points at
     * is left alone: it is a report's file, or an upload that stays private by mistake.
     */
    static final String RENAME_UPLOADS_UNDER_RESERVED_NAMES =
            """
            UPDATE digital_media SET name = ? || name
            WHERE name IN (?, ?)
              AND id NOT IN (
                  SELECT digital_media_id FROM global.report WHERE schema = current_schema())
              AND id NOT IN (
                  SELECT f.digital_media_id
                  FROM global.report_fill f
                  JOIN global.report r ON r.id = f.report_id
                  WHERE r.schema = current_schema())
            """;

    @Override
    public void doUpdateScopedBySchema(Connection connection) {
        try (PreparedStatement pst =
                connection.prepareStatement(RENAME_UPLOADS_UNDER_RESERVED_NAMES)) {
            pst.setString(1, DigitalMediaBO.UPLOAD_PREFIX);
            pst.setString(2, ReportMediaRegistry.TEMPLATE_FILE_NAME);
            pst.setString(3, ReportMediaRegistry.FILL_FILE_NAME);

            pst.executeUpdate();
        } catch (Exception e) {
            throw new UpdateException("Could not rename uploads under reserved report names", e);
        }

        try (PreparedStatement pst = connection.prepareStatement(RESERVE_LEGACY_REPORT_MEDIA)) {
            pst.setString(1, ReportMediaRegistry.LEGACY_TEMPLATE_FILE_NAME);
            pst.setString(2, ReportMediaRegistry.RESERVED_LEGACY_TEMPLATE_FILE_NAME);
            pst.setString(3, ReportMediaRegistry.RESERVED_LEGACY_FILL_FILE_NAME);
            pst.setString(4, ReportMediaRegistry.LEGACY_TEMPLATE_FILE_NAME);
            pst.setString(5, ReportMediaRegistry.LEGACY_FILL_FILE_NAME);

            pst.executeUpdate();
        } catch (Exception e) {
            throw new UpdateException("Could not reserve the names of legacy report media", e);
        }
    }
}
