package biblivre.administration.reports.v2.persistence;

import biblivre.administration.reports.v2.model.Report;
import biblivre.administration.reports.v2.model.ReportFill;
import biblivre.core.AbstractDAO;
import biblivre.core.exceptions.DAOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class ReportFillRepositoryImpl extends AbstractDAO implements ReportFillRepository {

    @Override
    public ReportFill save(ReportFill reportFill) {
        return withTransactionContext(
                connection -> {
                    insertFill(connection, reportFill);
                    insertFillParameters(connection, reportFill);
                    return reportFill;
                });
    }

    @Override
    public Optional<ReportFill> findById(long id) {
        try (Connection connection = datasource.getConnection();
                PreparedStatement pst =
                        connection.prepareStatement(
                                """
                                SELECT f.id, f.digital_media_id, r.id AS report_id, r.schema
                                FROM global.report_fill f
                                JOIN global.report r ON r.id = f.report_id
                                WHERE f.id = ?
                                """)) {
            pst.setLong(1, id);
            try (ResultSet rs = pst.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }

                Report report = new Report();
                report.setId(rs.getLong("report_id"));
                report.setSchema(rs.getString("schema"));

                return Optional.of(
                        new ReportFill(
                                rs.getLong("id"),
                                Collections.emptyMap(),
                                report,
                                rs.getInt("digital_media_id")));
            }
        } catch (Exception e) {
            throw new DAOException(e);
        }
    }

    @Override
    public boolean sharesMediaId(ReportFill reportFill) {
        try (Connection connection = datasource.getConnection();
                PreparedStatement pst =
                        connection.prepareStatement(
                                """
                                SELECT EXISTS (
                                    SELECT 1 FROM global.report_fill
                                    WHERE digital_media_id = ? AND id <> ?)
                                """)) {
            pst.setInt(1, reportFill.getDigitalMediaId());
            pst.setLong(2, reportFill.getId());

            try (ResultSet rs = pst.executeQuery()) {
                rs.next();

                return rs.getBoolean(1);
            }
        } catch (Exception e) {
            throw new DAOException(e);
        }
    }

    private static void insertFill(Connection connection, ReportFill reportFill) throws Exception {
        try (PreparedStatement pst =
                connection.prepareStatement(
                        """
                        INSERT INTO global.report_fill (report_id, digital_media_id)
                        VALUES (?, ?)
                        """,
                        Statement.RETURN_GENERATED_KEYS)) {
            pst.setLong(1, reportFill.getReport().getId());
            pst.setInt(2, reportFill.getDigitalMediaId());
            pst.executeUpdate();

            try (ResultSet keys = pst.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new DAOException(new Exception("Missing generated report fill id"));
                }
                reportFill.setId(keys.getLong(1));
            }
        }
    }

    private static void insertFillParameters(Connection connection, ReportFill reportFill)
            throws Exception {
        Map<String, String> parameters = reportFill.getFillParameters();
        if (parameters == null || parameters.isEmpty()) {
            return;
        }

        try (PreparedStatement pst =
                connection.prepareStatement(
                        """
                        INSERT INTO global.report_fill_parameters
                            (report_fill_id, parameter_name, parameter_value)
                        VALUES (?, ?, ?)
                        """)) {
            for (Map.Entry<String, String> entry : parameters.entrySet()) {
                pst.setLong(1, reportFill.getId());
                pst.setString(2, entry.getKey());
                pst.setString(3, entry.getValue());
                pst.addBatch();
            }
            pst.executeBatch();
        }
    }
}
