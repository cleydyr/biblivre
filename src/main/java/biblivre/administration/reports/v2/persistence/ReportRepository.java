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
     * <p>Report files still under their legacy names are first renamed to the reserved names in
     * every library, so they stay private once the records are gone.
     *
     * @return the ids of the current library's media that are this report's own files, its template
     *     and generated PDFs, and can be deleted. A media is left out when no file of the current
     *     library with this id has the reserved name, or when another report or fill still points
     *     at its id: before reports were scoped to libraries, a PDF may sit in another library, and
     *     media ids are only unique within a library.
     */
    List<Integer> deleteById(Long id);

    void deleteAll();
}
