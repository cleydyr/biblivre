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
}
