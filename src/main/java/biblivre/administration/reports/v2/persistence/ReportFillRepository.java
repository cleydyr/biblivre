package biblivre.administration.reports.v2.persistence;

import biblivre.administration.reports.v2.model.ReportFill;
import java.util.Optional;

public interface ReportFillRepository {
    ReportFill save(ReportFill reportFill);

    /**
     * Finds a fill with its template's id and schema (other template fields and the fill parameters
     * are not loaded).
     */
    Optional<ReportFill> findById(long id);

    /**
     * Whether another fill, of any report, points at the same media id. Before reports were scoped
     * to libraries, a PDF could be stored in a library other than its report's, so such an id may
     * name a file of another report.
     */
    boolean sharesMediaId(ReportFill reportFill);
}
