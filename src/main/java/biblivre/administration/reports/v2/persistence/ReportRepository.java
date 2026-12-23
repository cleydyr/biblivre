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

    /**
     * Deletes a template with its parameters and fills, holding a lock on the template so a fill
     * being recorded meanwhile either is deleted too or fails.
     *
     * @return the digital media ids of the deleted fills' PDFs
     */
    List<Integer> deleteById(Long id);

    void deleteAll();
}
