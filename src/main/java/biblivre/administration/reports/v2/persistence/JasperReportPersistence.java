package biblivre.administration.reports.v2.persistence;

import biblivre.administration.reports.v2.exception.ReportException;
import biblivre.administration.reports.v2.model.JasperReportImpl;

public interface JasperReportPersistence {
    /**
     * Validates and compiles a JRXML template in memory, without storing it.
     *
     * @throws ReportException if the template is refused by the validator or does not compile
     */
    JasperReportImpl compile(byte[] jrxml) throws ReportException;

    /** Stores a template's JRXML source and returns its digital media id. */
    long save(byte[] jrxml) throws ReportException;

    /**
     * Loads a stored template's JRXML source, validates it again and compiles it.
     *
     * @throws ReportException if there is no source for {@code id}, for instance for templates
     *     stored compiled by earlier versions, which must be uploaded again
     */
    JasperReportImpl getById(long id) throws ReportException;
}
