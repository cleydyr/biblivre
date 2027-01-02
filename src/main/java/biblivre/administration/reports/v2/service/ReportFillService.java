package biblivre.administration.reports.v2.service;

import biblivre.administration.reports.v2.exception.ReportException;
import biblivre.administration.reports.v2.model.JasperReportImpl;
import biblivre.administration.reports.v2.model.Report;
import biblivre.administration.reports.v2.model.ReportFill;
import biblivre.administration.reports.v2.persistence.JasperReportPersistence;
import biblivre.administration.reports.v2.persistence.ReportFillRepository;
import biblivre.administration.reports.v2.persistence.ReportMediaRegistry;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.file.BiblivreFile;
import biblivre.core.file.MemoryFile;
import biblivre.digitalmedia.DigitalMediaDAO;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.sql.Statement;
import java.text.AttributedCharacterIterator.Attribute;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import net.sf.jasperreports.engine.*;
import net.sf.jasperreports.engine.base.JRBaseFont;
import net.sf.jasperreports.engine.util.JRTextAttribute;
import net.sf.jasperreports.export.SimpleExporterInput;
import net.sf.jasperreports.export.SimpleOutputStreamExporterOutput;
import net.sf.jasperreports.pdf.JRPdfExporter;
import net.sf.jasperreports.pdf.common.FontRecipient;
import net.sf.jasperreports.repo.RepositoryContext;
import net.sf.jasperreports.repo.RepositoryService;
import net.sf.jasperreports.repo.Resource;
import net.sf.jasperreports.repo.ResourceInfo;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class ReportFillService {

    /** Longest a report query may run, in seconds. */
    static final int QUERY_TIMEOUT_SECONDS = 60;

    /** Most rows each query of a report may return. */
    static final int MAX_RECORDS = 10_000;

    /** Largest PDF a fill may produce, in bytes. */
    static final int MAX_PDF_BYTES = 20 * 1024 * 1024;

    /** Most fills that may run at once in one library. */
    static final int MAX_CONCURRENT_FILLS_PER_LIBRARY = 2;

    /** Most fills that may run at once across all libraries. */
    static final int MAX_CONCURRENT_FILLS = 4;

    static final String BUSY_MESSAGE =
            "Há muitos relatórios sendo gerados no momento. Tente novamente em instantes.";

    static final String TIMEOUT_MESSAGE =
            "O relatório demorou demais para ser gerado. Use filtros que reduzam os dados.";

    static final String TOO_LARGE_MESSAGE =
            "O relatório gerado é grande demais. Use filtros que reduzam os dados.";

    static final String TOO_MANY_ROWS_MESSAGE =
            "O relatório tem uma consulta com mais de 10.000 linhas."
                    + " Use filtros que reduzam os dados.";

    static final String FAILURE_MESSAGE =
            "Erro ao gerar o relatório. Verifique a consulta e os parâmetros do modelo.";

    /** SQLSTATE of a statement cancelled by statement_timeout. */
    private static final String QUERY_CANCELED = "57014";

    private static final Logger log = LoggerFactory.getLogger(ReportFillService.class);

    private final Semaphore fills = new Semaphore(MAX_CONCURRENT_FILLS);

    private final Map<String, Semaphore> fillsByLibrary = new ConcurrentHashMap<>();

    private int maxPdfBytes = MAX_PDF_BYTES;

    private ReportService reportService;

    private ReportFillRepository reportFillRepository;

    private JasperReportPersistence jasperReportPersistence;

    private DigitalMediaDAO digitalMediaDAO;

    private DataSource datasource;

    private ReportMediaRegistry reportMediaRegistry;

    public ReportFill createReportFill(long reportId, Map<String, String> fillParameters)
            throws ReportException {
        Report report = reportService.findInCurrentLibrary(reportId);

        reportMediaRegistry.requireReservedNames();

        // Loading compiles the template, so it counts against the fill limits too.
        byte[] bytes =
                withFillPermits(
                        () -> {
                            JasperReportImpl compileReport =
                                    jasperReportPersistence.getById(report.getDigitalMediaId());

                            Map<String, Object> parameters =
                                    adaptParameters(
                                            fillParameters == null ? Map.of() : fillParameters,
                                            compileReport.getParameters());

                            return fillReadOnly(compileReport.getJasperReport(), parameters);
                        });

        int reportFillDigitalMediaId =
                digitalMediaDAO.save(
                        new MemoryFile(
                                ReportMediaRegistry.FILL_FILE_NAME,
                                "application/pdf",
                                bytes.length,
                                new ByteArrayInputStream(bytes)));

        ReportFill reportFill = new ReportFill(0, fillParameters, report, reportFillDigitalMediaId);

        try {
            return reportFillRepository.save(reportFill);
        } catch (RuntimeException e) {
            // Such as when the template was deleted meanwhile. The PDF is private by its name
            // either way; this only keeps it from taking up space.
            digitalMediaDAO.delete(reportFillDigitalMediaId);

            throw new ReportException("Não foi possível registrar o relatório gerado.", e);
        }
    }

    /**
     * Reads the PDF of a fill from the current library.
     *
     * <p>Only a PDF stored by this version is served: it is in the report's library, under the name
     * that only reports are stored with. A PDF stored before may be in another library, so its id
     * may name another file here; such PDFs stay private and the report is generated again.
     *
     * @return empty if the fill does not exist, belongs to another library, has no PDF, or shares
     *     its media id with another fill
     */
    public Optional<byte[]> getReportFillPdf(long reportFillId) throws ReportException {
        Optional<ReportFill> fill =
                reportFillRepository
                        .findById(reportFillId)
                        .filter(
                                found ->
                                        SchemaThreadLocal.isCurrentSchema(
                                                found.getReport().getSchema()));

        if (fill.isEmpty() || reportFillRepository.sharesMediaId(fill.get())) {
            return Optional.empty();
        }

        try (BiblivreFile file =
                digitalMediaDAO.load(
                        fill.get().getDigitalMediaId(), ReportMediaRegistry.FILL_FILE_NAME)) {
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
     * Loads a generated PDF, stored under its current name, under the name it had before, or under
     * the reserved name the upgrade gave that one.
     */
    /**
     * Fills the report inside a read-only transaction that is always rolled back, so neither the
     * query nor anything it calls can change data, and session settings it makes ({@code SET},
     * {@code set_config}) are undone before the connection returns to the pool. The query is
     * bounded by a server-side statement timeout, a JDBC timeout and a row limit past which the
     * fill is refused, the PDF by a size limit, and the number of fills running at once per library
     * and overall, since each one holds its whole report in memory.
     *
     * <p>Failures carry a message safe to show the user; database and Jasper details are only
     * logged.
     */
    byte[] fill(JasperReport jasperReport, Map<String, Object> parameters) throws ReportException {
        return withFillPermits(() -> fillReadOnly(jasperReport, parameters));
    }

    /** Work done while holding a fill permit. */
    @FunctionalInterface
    private interface FillWork<T> {
        T run() throws ReportException;
    }

    /**
     * Runs the work while holding a permit of the current library and one of the server, or refuses
     * it at once with {@link #BUSY_MESSAGE} if either has none left.
     */
    private <T> T withFillPermits(FillWork<T> work) throws ReportException {
        Semaphore libraryFills =
                fillsByLibrary.computeIfAbsent(
                        String.valueOf(SchemaThreadLocal.get()),
                        library -> new Semaphore(MAX_CONCURRENT_FILLS_PER_LIBRARY));

        if (!libraryFills.tryAcquire()) {
            throw new ReportException(BUSY_MESSAGE);
        }

        try {
            if (!fills.tryAcquire()) {
                throw new ReportException(BUSY_MESSAGE);
            }

            try {
                return work.run();
            } finally {
                fills.release();
            }
        } finally {
            libraryFills.release();
        }
    }

    private byte[] fillReadOnly(JasperReport jasperReport, Map<String, Object> parameters)
            throws ReportException {
        SimpleJasperReportsContext context = new NoResourcesContext();
        context.setProperty(
                "net.sf.jasperreports.jdbc.query.timeout", String.valueOf(QUERY_TIMEOUT_SECONDS));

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
                                .fill(
                                        jasperReport,
                                        new HashMap<>(parameters),
                                        limitRows(connection));

                BoundedOutputStream pdf = new BoundedOutputStream(maxPdfBytes);

                JRPdfExporter exporter = new BuiltInFontsPdfExporter(context);
                exporter.setExporterInput(new SimpleExporterInput(jasperPrint));
                exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(pdf));
                exporter.exportReport();

                return pdf.toByteArray();
            } finally {
                connection.rollback();
                connection.setAutoCommit(autoCommit);
            }
        } catch (JRException | SQLException | RuntimeException e) {
            throw failure(e);
        }
    }

    /**
     * Wraps a connection so that reading more than {@link #MAX_RECORDS} rows from a query fails,
     * instead of leaving rows out of the report and its totals. This covers the main query and
     * those of sub-datasets, such as a crosstab's. Jasper's {@code REPORT_MAX_COUNT} does neither:
     * it cuts the rows silently, and only those of the main query.
     */
    static Connection limitRows(Connection connection) {
        return proxy(
                Connection.class,
                (method, arguments) -> {
                    Object result = method.invoke(connection, arguments);

                    return result instanceof Statement statement
                            ? limitRows(method.getReturnType(), statement)
                            : result;
                });
    }

    private static Object limitRows(Class<?> type, Statement statement) {
        return proxy(
                type,
                (method, arguments) -> {
                    if (method.getName().startsWith("execute")) {
                        // One row past the limit, to tell a full result from a cut one. A lower
                        // maximum set by the template is kept.
                        int maxRows = statement.getMaxRows();

                        if (maxRows == 0 || maxRows > MAX_RECORDS) {
                            statement.setMaxRows(MAX_RECORDS + 1);
                        }
                    }

                    Object result = method.invoke(statement, arguments);

                    return result instanceof ResultSet resultSet ? limitRows(resultSet) : result;
                });
    }

    private static ResultSet limitRows(ResultSet resultSet) {
        AtomicInteger rows = new AtomicInteger();

        return proxy(
                ResultSet.class,
                (method, arguments) -> {
                    Object result = method.invoke(resultSet, arguments);

                    if ("next".equals(method.getName())
                            && Boolean.TRUE.equals(result)
                            && rows.incrementAndGet() > MAX_RECORDS) {
                        throw new TooManyRowsException();
                    }

                    return result;
                });
    }

    /** Handles a call to a proxied JDBC object. */
    @FunctionalInterface
    private interface JdbcCall {
        Object handle(Method method, Object[] arguments) throws Throwable;
    }

    /** Proxies a JDBC object, throwing the driver's own exceptions. */
    private static <T> T proxy(Class<T> type, JdbcCall call) {
        return type.cast(
                Proxy.newProxyInstance(
                        Connection.class.getClassLoader(),
                        new Class<?>[] {type},
                        (proxy, method, arguments) -> {
                            try {
                                return call.handle(method, arguments);
                            } catch (InvocationTargetException e) {
                                throw e.getCause();
                            }
                        }));
    }

    static ReportException failure(Exception e) {
        if (ExceptionUtils.indexOfType(e, PdfTooLargeException.class) >= 0) {
            log.warn("Report fill refused: {}", ExceptionUtils.getRootCauseMessage(e));

            return new ReportException(TOO_LARGE_MESSAGE, e);
        }

        if (ExceptionUtils.indexOfType(e, TooManyRowsException.class) >= 0) {
            log.warn("Report fill refused: {}", ExceptionUtils.getRootCauseMessage(e));

            return new ReportException(TOO_MANY_ROWS_MESSAGE, e);
        }

        boolean timedOut =
                ExceptionUtils.getThrowableList(e).stream()
                        .anyMatch(
                                cause ->
                                        cause instanceof SQLTimeoutException
                                                || (cause instanceof SQLException sql
                                                        && QUERY_CANCELED.equals(
                                                                sql.getSQLState())));

        if (timedOut) {
            log.warn("Report fill timed out after {} seconds", QUERY_TIMEOUT_SECONDS, e);

            return new ReportException(TIMEOUT_MESSAGE, e);
        }

        log.warn("Report fill failed", e);

        return new ReportException(FAILURE_MESSAGE, e);
    }

    /** The fonts every PDF reader has, which the exporter loads without reading any file. */
    private static final Set<String> BUILT_IN_PDF_FONTS =
            Set.of(
                    "Courier",
                    "Courier-Bold",
                    "Courier-BoldOblique",
                    "Courier-Oblique",
                    "Helvetica",
                    "Helvetica-Bold",
                    "Helvetica-BoldOblique",
                    "Helvetica-Oblique",
                    "Symbol",
                    "Times-Roman",
                    "Times-Bold",
                    "Times-BoldItalic",
                    "Times-Italic",
                    "ZapfDingbats");

    /** The font of text that names no other, in the variant without bold or italic. */
    private static final String DEFAULT_PDF_FONT = "Helvetica";

    /**
     * Exports to PDF using only the built-in PDF fonts. The PDF font name of a text run can come
     * from the data, through {@code <style pdfFontName="...">} in a field shown as styled text, and
     * the PDF library opens any file or URL it names. Other names are dropped, so the default font
     * is used.
     *
     * <p>Jasper prints bold and italic only with a font registered as an extension, and Biblivre
     * registers none, so text in the default font gets its bold or italic variant here.
     */
    private static final class BuiltInFontsPdfExporter extends JRPdfExporter {
        BuiltInFontsPdfExporter(JasperReportsContext context) {
            super(context);
        }

        @Override
        protected void setFont(
                Map<Attribute, Object> attributes,
                Locale locale,
                boolean setFontLines,
                FontRecipient recipient) {
            Object pdfFontName = attributes.get(JRTextAttribute.PDF_FONT_NAME);

            // Jasper fills in the default font's name when the template and the data give none.
            if (pdfFontName == null
                    || DEFAULT_PDF_FONT.equals(pdfFontName)
                    || !BUILT_IN_PDF_FONTS.contains(pdfFontName)) {
                Map<Attribute, Object> builtIn = new HashMap<>(attributes);
                builtIn.put(
                        JRTextAttribute.PDF_FONT_NAME, defaultPdfFont(new JRBaseFont(attributes)));

                super.setFont(builtIn, locale, setFontLines, recipient);
            } else {
                super.setFont(attributes, locale, setFontLines, recipient);
            }
        }

        private static String defaultPdfFont(JRFont font) {
            if (font.isBold()) {
                return DEFAULT_PDF_FONT + (font.isItalic() ? "-BoldOblique" : "-Bold");
            }

            return DEFAULT_PDF_FONT + (font.isItalic() ? "-Oblique" : "");
        }
    }

    /**
     * A Jasper context whose repository finds nothing, so neither the fill nor the PDF export can
     * load a file, URL or classpath resource by name. Names can come from the data as well as from
     * the template: a field shown as styled text can carry {@code <style pdfFontName="...">}, which
     * the exporter would otherwise fetch.
     */
    private static final class NoResourcesContext extends SimpleJasperReportsContext {
        private static final RepositoryService NO_RESOURCES =
                new RepositoryService() {
                    @Override
                    public Resource getResource(String uri) {
                        return null;
                    }

                    @Override
                    public void saveResource(String uri, Resource resource) {
                        throw new UnsupportedOperationException("Reports save no resources");
                    }

                    @Override
                    public <K extends Resource> K getResource(String uri, Class<K> resourceType) {
                        return null;
                    }

                    @Override
                    public <K extends Resource> K getResource(
                            RepositoryContext context, String uri, Class<K> resourceType) {
                        return null;
                    }

                    @Override
                    public ResourceInfo getResourceInfo(
                            RepositoryContext context, String location) {
                        return null;
                    }
                };

        @Override
        public <T> List<T> getExtensions(Class<T> extensionType) {
            if (RepositoryService.class.equals(extensionType)) {
                return List.of(extensionType.cast(NO_RESOURCES));
            }

            return super.getExtensions(extensionType);
        }
    }

    /** Collects bytes in memory and fails once more than {@code limit} are written. */
    private static final class BoundedOutputStream extends ByteArrayOutputStream {
        private final int limit;

        BoundedOutputStream(int limit) {
            this.limit = limit;
        }

        @Override
        public synchronized void write(int b) {
            ensureRoom(1);
            super.write(b);
        }

        @Override
        public synchronized void write(byte[] b, int off, int len) {
            ensureRoom(len);
            super.write(b, off, len);
        }

        private void ensureRoom(int length) {
            if ((long) count + length > limit) {
                throw new PdfTooLargeException(limit);
            }
        }
    }

    private static final class TooManyRowsException extends SQLException {
        TooManyRowsException() {
            super("A report query returns more than " + MAX_RECORDS + " rows");
        }
    }

    private static final class PdfTooLargeException extends RuntimeException {
        PdfTooLargeException(int limit) {
            super("The report PDF exceeds " + limit + " bytes");
        }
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

    /** Lowers the PDF size limit, for tests. */
    void setMaxPdfBytes(int maxPdfBytes) {
        this.maxPdfBytes = maxPdfBytes;
    }

    // Autowired methods
    @Autowired
    public void setReportMediaRegistry(ReportMediaRegistry reportMediaRegistry) {
        this.reportMediaRegistry = reportMediaRegistry;
    }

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
