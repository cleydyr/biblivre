package biblivre.administration.reports.v2.service;

import biblivre.administration.reports.v2.conversion.Jasper6JrxmlConverter;
import biblivre.administration.reports.v2.exception.ReportException;
import biblivre.administration.reports.v2.model.JasperReportImpl;
import biblivre.administration.reports.v2.model.Report;
import biblivre.administration.reports.v2.model.ReportParameter;
import biblivre.administration.reports.v2.persistence.JasperReportPersistence;
import biblivre.administration.reports.v2.persistence.ReportRepository;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.schemas.SchemaBO;
import biblivre.core.utils.Constants;
import biblivre.digitalmedia.DigitalMediaDAO;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;
import net.sf.jasperreports.engine.*;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
    private static final Logger log = LoggerFactory.getLogger(ReportService.class);

    /** Largest JRXML accepted, in bytes. */
    static final int MAX_TEMPLATE_SIZE = 1024 * 1024;

    private JasperReportPersistence jasperReportPersistence;

    private ReportRepository reportRepository;

    private SchemaBO schemaBO;

    private DigitalMediaDAO digitalMediaDAO;

    private Jasper6JrxmlConverter jasper6Converter;

    /**
     * Validates, compiles and stores an uploaded template. A template in the JasperReports 6 format
     * is converted to the 7 format first, and the converted template is what gets stored.
     */
    public Report compileReportTemplate(
            String name, String description, InputStream reportJRXMLDefinition, long fileSize)
            throws ReportException {
        validateLibrarySchema();

        byte[] jrxml = jasper6Converter.convertIfJasper6(readTemplate(reportJRXMLDefinition));

        // Validate and compile before storing anything, so refused templates leave nothing behind.
        JasperReportImpl compiledReport = jasperReportPersistence.compile(jrxml);

        List<ReportParameter> reportParameters =
                compiledReport.getParameters().stream()
                        .filter(Predicate.not(JRParameter::isSystemDefined))
                        .map(ReportService::toReportParameter)
                        .toList();

        long digitalMediaId = jasperReportPersistence.save(jrxml);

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

    /**
     * Deletes a template with its fills, including the stored JRXML and the generated PDFs, so no
     * file outlives the rows that keep it off the public media download.
     */
    public void deleteReport(Long reportTemplateId) throws ReportException {
        findInCurrentLibrary(reportTemplateId);

        // The records go first, in one transaction, so a failure leaves the template whole. Its
        // files are private by their names, so any left behind by a failure below stay private.
        // Only files shown to be this report's own are deleted: a legacy PDF may sit in another
        // library, under an id that the current library uses for an unrelated file.
        for (int mediaId : reportRepository.deleteById(reportTemplateId)) {
            deleteMedia(mediaId);
        }
    }

    /** Finds a template uploaded in the library of the current request. */
    Report findInCurrentLibrary(Long reportTemplateId) throws ReportException {
        return reportRepository
                .findByIdWithParameters(reportTemplateId)
                .filter(report -> SchemaThreadLocal.isCurrentSchema(report.getSchema()))
                .orElseThrow(() -> new ReportException("Modelo de relatório não encontrado."));
    }

    private static byte[] readTemplate(InputStream inputStream) throws ReportException {
        try (inputStream) {
            byte[] jrxml = inputStream.readNBytes(MAX_TEMPLATE_SIZE + 1);

            if (jrxml.length > MAX_TEMPLATE_SIZE) {
                throw new ReportException("O modelo de relatório excede o tamanho máximo de 1 MB.");
            }

            return jrxml;
        } catch (IOException e) {
            throw new ReportException("Não foi possível ler o modelo de relatório.", e);
        }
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

    private void deleteMedia(int digitalMediaId) {
        try {
            digitalMediaDAO.delete(digitalMediaId);
        } catch (RuntimeException e) {
            log.warn("Could not delete report media {}", digitalMediaId, e);
        }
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

    @Autowired
    public void setJasper6Converter(Jasper6JrxmlConverter jasper6Converter) {
        this.jasper6Converter = jasper6Converter;
    }

    @Autowired
    public void setDigitalMediaDAO(DigitalMediaDAO digitalMediaDAO) {
        this.digitalMediaDAO = digitalMediaDAO;
    }
}
