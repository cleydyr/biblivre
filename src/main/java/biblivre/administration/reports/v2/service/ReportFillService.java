package biblivre.administration.reports.v2.service;

import biblivre.administration.reports.v2.exception.ReportException;
import biblivre.administration.reports.v2.model.JasperReportImpl;
import biblivre.administration.reports.v2.model.Report;
import biblivre.administration.reports.v2.model.ReportFill;
import biblivre.administration.reports.v2.persistence.JasperReportPersistence;
import biblivre.administration.reports.v2.persistence.ReportFillRepository;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.file.BiblivreFile;
import biblivre.core.file.MemoryFile;
import biblivre.digitalmedia.DigitalMediaDAO;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;
import net.sf.jasperreports.engine.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class ReportFillService {
    static final String PDF_FILE_NAME = "report.pdf";

    /** Longest a report query may run, in seconds. */
    static final int QUERY_TIMEOUT_SECONDS = 120;

    /** Most rows a report may print. */
    static final int MAX_RECORDS = 50_000;

    private ReportService reportService;

    private ReportFillRepository reportFillRepository;

    private JasperReportPersistence jasperReportPersistence;

    private DigitalMediaDAO digitalMediaDAO;

    private DataSource datasource;

    public ReportFill createReportFill(long reportId, Map<String, String> fillParameters)
            throws ReportException {
        Report report = reportService.findInCurrentLibrary(reportId);

        JasperReportImpl compileReport =
                jasperReportPersistence.getById(report.getDigitalMediaId());

        Map<String, Object> parameters =
                adaptParameters(
                        fillParameters == null ? Map.of() : fillParameters,
                        compileReport.getParameters());

        byte[] bytes = fill(compileReport.getJasperReport(), parameters);

        int reportFillDigitalMediaId =
                digitalMediaDAO.save(
                        new MemoryFile(
                                PDF_FILE_NAME,
                                "application/pdf",
                                bytes.length,
                                new ByteArrayInputStream(bytes)));

        ReportFill reportFill = new ReportFill(0, fillParameters, report, reportFillDigitalMediaId);

        return reportFillRepository.save(reportFill);
    }

    /**
     * Reads the PDF of a fill from the current library.
     *
     * @return empty if the fill does not exist, belongs to another library or has no PDF
     */
    public Optional<byte[]> getReportFillPdf(long reportFillId) throws ReportException {
        Optional<ReportFill> fill =
                reportFillRepository
                        .findById(reportFillId)
                        .filter(
                                found ->
                                        SchemaThreadLocal.isCurrentSchema(
                                                found.getReport().getSchema()));

        if (fill.isEmpty()) {
            return Optional.empty();
        }

        try (BiblivreFile file =
                digitalMediaDAO.load(fill.get().getDigitalMediaId(), PDF_FILE_NAME)) {
            if (file == null) {
                return Optional.empty();
            }

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            file.copy(outputStream);

            return Optional.of(outputStream.toByteArray());
        } catch (Exception e) {
            throw new ReportException("Não foi possível carregar o relatório gerado.", e);
        }
    }

    /**
     * Fills the report inside a read-only transaction that is always rolled back, so neither the
     * query nor anything it calls can change data, and session settings it makes ({@code SET},
     * {@code set_config}) are undone before the connection returns to the pool. The query is
     * bounded by a server-side statement timeout, a JDBC timeout and a row limit.
     */
    private byte[] fill(
            net.sf.jasperreports.engine.JasperReport jasperReport, Map<String, Object> parameters)
            throws ReportException {
        SimpleJasperReportsContext context = new SimpleJasperReportsContext();
        context.setProperty(
                "net.sf.jasperreports.jdbc.query.timeout", String.valueOf(QUERY_TIMEOUT_SECONDS));

        Map<String, Object> fillParameters = new HashMap<>(parameters);
        fillParameters.put(JRParameter.REPORT_MAX_COUNT, MAX_RECORDS);

        try (Connection connection = datasource.getConnection()) {
            boolean autoCommit = connection.getAutoCommit();

            connection.setAutoCommit(false);

            try {
                try (Statement statement = connection.createStatement()) {
                    statement.execute("SET TRANSACTION READ ONLY");
                    statement.execute(
                            "SET LOCAL statement_timeout = '" + QUERY_TIMEOUT_SECONDS + "s'");
                }

                JasperPrint jasperPrint =
                        JasperFillManager.getInstance(context)
                                .fill(jasperReport, fillParameters, connection);

                return JasperExportManager.getInstance(context).exportToPdf(jasperPrint);
            } finally {
                connection.rollback();
                connection.setAutoCommit(autoCommit);
            }
        } catch (JRException | SQLException e) {
            throw new ReportException("Erro ao gerar o relatório: " + rootMessage(e), e);
        }
    }

    private static String rootMessage(Throwable throwable) {
        Throwable root = throwable;

        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }

        return root.getMessage();
    }

    /**
     * Converts the submitted values to the types the template declares. Only parameters the
     * template declares itself are accepted; built-in Jasper parameters cannot be set.
     */
    private Map<String, Object> adaptParameters(
            Map<String, String> fillParameters, Collection<JRParameter> parameters)
            throws ReportException {
        Map<String, Object> adapted = new HashMap<>();

        for (Map.Entry<String, String> entry : fillParameters.entrySet()) {
            Optional<JRParameter> parameter =
                    parameters.stream()
                            .filter(p -> !p.isSystemDefined())
                            .filter(p -> p.getName().equals(entry.getKey()))
                            .findFirst();

            if (parameter.isEmpty()) {
                throw new ReportException("Parâmetro desconhecido: " + entry.getKey());
            }

            try {
                adapted.put(
                        entry.getKey(), convert(entry.getValue(), parameter.get().getValueClass()));
            } catch (RuntimeException e) {
                throw new ReportException(
                        "Valor inválido para o parâmetro " + entry.getKey() + ".", e);
            }
        }

        return adapted;
    }

    private static <T> T convert(String value, Class<T> clazz) {
        return switch (clazz.getName()) {
            case "java.lang.String" -> clazz.cast(value);
            case "java.lang.Integer" -> clazz.cast(Integer.parseInt(value));
            case "java.lang.Long" -> clazz.cast(Long.parseLong(value));
            case "java.lang.Float" -> clazz.cast(Float.parseFloat(value));
            case "java.lang.Double" -> clazz.cast(Double.parseDouble(value));
            case "java.lang.Boolean" -> clazz.cast(Boolean.parseBoolean(value));
            case "java.time.LocalDate" -> clazz.cast(java.time.LocalDate.parse(value));
            case "java.time.LocalDateTime" -> clazz.cast(java.time.LocalDateTime.parse(value));
            default ->
                    throw new IllegalArgumentException(
                            "Unsupported parameter type: " + clazz.getName());
        };
    }

    // Autowired methods
    @Autowired
    public void setReportService(ReportService reportService) {
        this.reportService = reportService;
    }

    @Autowired
    public void setReportFillRepository(ReportFillRepository reportFillRepository) {
        this.reportFillRepository = reportFillRepository;
    }

    @Autowired
    public void setJasperReportPersistence(JasperReportPersistence jasperReportPersistence) {
        this.jasperReportPersistence = jasperReportPersistence;
    }

    @Autowired
    public void setDigitalMediaDAO(DigitalMediaDAO digitalMediaDAO) {
        this.digitalMediaDAO = digitalMediaDAO;
    }

    @Autowired
    public void setDatasource(DataSource datasource) {
        this.datasource = datasource;
    }
}
