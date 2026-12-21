package biblivre.administration.reports.v2.service;

import biblivre.administration.reports.v2.exception.ReportException;
import biblivre.administration.reports.v2.model.JasperReportImpl;
import biblivre.administration.reports.v2.model.Report;
import biblivre.administration.reports.v2.model.ReportParameter;
import biblivre.administration.reports.v2.persistence.JasperReportPersistence;
import biblivre.administration.reports.v2.persistence.ReportRepository;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.schemas.SchemaBO;
import biblivre.core.utils.Constants;
import java.io.InputStream;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;
import net.sf.jasperreports.engine.*;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * This class is a service for the report module. It is responsible for handling the business logic
 * for the report module.
 *
 * <p>Templates belong to the library they were uploaded in: other libraries neither see nor change
 * them.
 */
@Service
public class ReportService {
    private JasperReportPersistence jasperReportPersistence;

    private ReportRepository reportRepository;

    private SchemaBO schemaBO;

    public Report compileReportTemplate(
            String name, String description, InputStream reportJRXMLDefinition, long fileSize)
            throws ReportException {
        validateLibrarySchema();

        long digitalMediaId = jasperReportPersistence.compile(reportJRXMLDefinition, fileSize);

        JasperReportImpl compiledReport = jasperReportPersistence.getById(digitalMediaId);

        Collection<JRParameter> jrParameters = compiledReport.getParameters();

        List<ReportParameter> reportParameters =
                jrParameters.stream()
                        .filter(Predicate.not(JRParameter::isSystemDefined))
                        .map(ReportService::toReportParameter)
                        .toList();

        Report report =
                new Report(
                        0,
                        name,
                        description,
                        reportParameters,
                        Collections.emptyList(),
                        SchemaThreadLocal.get(),
                        digitalMediaId);

        reportParameters.forEach(reportParameter -> reportParameter.setReport(report));

        return reportRepository.save(report);
    }

    public List<Report> getReportTemplates() {
        return reportRepository.findAllWithParametersBySchema(SchemaThreadLocal.get());
    }

    public Report updateReport(Long reportTemplateId, String name, String description)
            throws ReportException {
        Report existingReport = findInCurrentLibrary(reportTemplateId);

        Report newReport =
                new Report(
                        reportTemplateId,
                        name,
                        description,
                        existingReport.getParameters(),
                        existingReport.getFills(),
                        existingReport.getSchema(),
                        existingReport.getDigitalMediaId());

        return reportRepository.save(newReport);
    }

    public void deleteReport(Long reportTemplateId) throws ReportException {
        findInCurrentLibrary(reportTemplateId);

        reportRepository.deleteById(reportTemplateId);
    }

    /** Finds a template uploaded in the library of the current request. */
    Report findInCurrentLibrary(Long reportTemplateId) throws ReportException {
        return reportRepository
                .findByIdWithParameters(reportTemplateId)
                .filter(report -> isCurrentLibrary(report.getSchema()))
                .orElseThrow(() -> new ReportException("Modelo de relatório não encontrado."));
    }

    static boolean isCurrentLibrary(String schema) {
        String current = SchemaThreadLocal.get();

        return StringUtils.isNotBlank(current) && current.equals(schema);
    }

    private void validateLibrarySchema() throws ReportException {
        String schema = SchemaThreadLocal.get();

        if (StringUtils.isBlank(schema)
                || Constants.GLOBAL_SCHEMA.equals(schema)
                || !schemaBO.isLoaded(schema)) {
            throw new ReportException(
                    "Selecione uma biblioteca válida antes de enviar o modelo de relatório.");
        }
    }

    private static ReportParameter toReportParameter(JRParameter jrParameter) {
        return new ReportParameter(
                0,
                jrParameter.getName(),
                jrParameter.getValueClassName(),
                jrParameter.getDescription(),
                null);
    }

    @Autowired
    public void setReportPersistence(JasperReportPersistence jasperReportPersistence) {
        this.jasperReportPersistence = jasperReportPersistence;
    }

    @Autowired
    public void setReportRepository(ReportRepository reportRepository) {
        this.reportRepository = reportRepository;
    }

    @Autowired
    public void setSchemaBO(SchemaBO schemaBO) {
        this.schemaBO = schemaBO;
    }
}
