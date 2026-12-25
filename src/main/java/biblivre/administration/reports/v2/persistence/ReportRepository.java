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
     * <p>Report files still under their legacy names are first renamed to reserved names in every
     * library, so they stay private once the records are gone. They are never returned for
     * deletion.
     *
     * @return the ids of the current library's media that this version stored for this report, its
     *     template and generated PDFs, under their reserved names, and that no other report or fill
     *     points at. These can be deleted.
     */
    List<Integer> deleteById(Long id);

    void deleteAll();
}
