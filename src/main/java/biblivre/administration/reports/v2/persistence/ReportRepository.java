package biblivre.administration.reports.v2.persistence;

import biblivre.administration.reports.v2.model.Report;
import java.util.List;
import java.util.Optional;

public interface ReportRepository {
    Report save(Report report);

    List<Report> findAllWithParameters();

    /** Templates uploaded in {@code schema}, with their parameters. */
    List<Report> findAllWithParametersBySchema(String schema);

    Optional<Report> findByIdWithParameters(Long id);

    Optional<Report> findById(Long id);

    /** Digital media ids of the PDFs generated from a template. */
    List<Integer> findFillDigitalMediaIds(Long reportId);

    void deleteById(Long id);

    void deleteAll();
}
