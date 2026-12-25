package biblivre.update.v6_0_0$9_0_20$alpha;

import biblivre.administration.reports.v2.persistence.ReportMediaRegistry;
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

    @Override
    public void doUpdateScopedBySchema(Connection connection) {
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
