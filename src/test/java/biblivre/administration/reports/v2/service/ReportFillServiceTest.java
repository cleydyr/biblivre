package biblivre.administration.reports.v2.service;

import static biblivre.administration.reports.v2.service.ReportFillService.MAX_RECORDS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import biblivre.AbstractContainerDatabaseTest;
import biblivre.TestDatasourceConfiguration;
import biblivre.administration.reports.v2.exception.ReportException;
import biblivre.administration.reports.v2.model.Report;
import biblivre.administration.reports.v2.model.ReportFill;
import biblivre.administration.reports.v2.persistence.ReportMediaRegistry;
import biblivre.administration.reports.v2.persistence.ReportRepository;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.file.MemoryFile;
import biblivre.digitalmedia.BaseDigitalMediaDAO;
import biblivre.digitalmedia.DigitalMediaBO;
import biblivre.digitalmedia.DigitalMediaEncodingUtil;
import biblivre.digitalmedia.DirectMediaStore;
import com.lowagie.text.pdf.PdfDictionary;
import com.lowagie.text.pdf.PdfName;
import com.lowagie.text.pdf.PdfReader;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperReport;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@Import({TestDatasourceConfiguration.class})
@ActiveProfiles("test")
class ReportFillServiceTest extends AbstractContainerDatabaseTest {

    @Autowired private ReportService reportService;

    @Autowired private ReportFillService reportFillService;

    @Autowired private ReportRepository reportRepository;

    @Autowired private ReportMediaRegistry reportMediaRegistry;

    @Autowired private DigitalMediaBO digitalMediaBO;

    @Autowired private BaseDigitalMediaDAO digitalMediaDAO;

    @Autowired private DataSource dataSource;

    private static String template(String query) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <jasperReport name="fill" pageWidth="595" pageHeight="842" columnWidth="555" leftMargin="20" rightMargin="20" topMargin="20" bottomMargin="20">
                    <parameter name="nome" class="java.lang.String"/>
                    <query language="sql"><![CDATA[%s]]></query>
                    <field name="valor" class="java.lang.String"/>
                    <detail>
                        <band height="20">
                            <element kind="textField" x="0" y="0" width="555" height="20">
                                <expression><![CDATA[$F{valor}]]></expression>
                            </element>
                        </band>
                    </detail>
                </jasperReport>
                """
                .formatted(query);
    }

    @AfterEach
    void cleanUp() {
        SchemaThreadLocal.setSchema("single");

        reportRepository.deleteAll();

        for (var media : digitalMediaDAO.list()) {
            digitalMediaDAO.delete(media.getId());
        }
    }

    private Report upload(String query) throws ReportException {
        String jrxml = template(query);

        return reportService.compileReportTemplate(
                "Report", "", new ByteArrayInputStream(jrxml.getBytes()), jrxml.length());
    }

    @Test
    void noReportFileIsStoredUntilTheLibraryUpdateHasFinished() throws Exception {
        SchemaThreadLocal.setSchema("single");

        Report report = upload("SELECT 'a' AS valor");

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            // As when this version's update of the library failed and runs again at next start.
            statement.executeUpdate(
                    "DELETE FROM single.versions WHERE installed_versions = 'v6_0_0$9_0_20$alpha'");
        }

        try {
            assertThrows(
                    ReportException.class,
                    () -> reportFillService.createReportFill(report.getId(), Map.of()));
            assertThrows(ReportException.class, () -> upload("SELECT 'b' AS valor"));
        } finally {
            try (Connection connection = dataSource.getConnection();
                    Statement statement = connection.createStatement()) {
                statement.executeUpdate(
                        "INSERT INTO single.versions (installed_versions)"
                                + " VALUES ('v6_0_0$9_0_20$alpha')");
            }
        }

        assertTrue(reportFillService.createReportFill(report.getId(), Map.of()).getId() > 0);
    }

    @Test
    void createReportFill_generatesAPdfOnlyTheFillApiServes() throws Exception {
        SchemaThreadLocal.setSchema("single");

        Report report = upload("SELECT $P{nome}::text AS valor");

        ReportFill fill = reportFillService.createReportFill(report.getId(), Map.of("nome", "x"));

        byte[] pdf = reportFillService.getReportFillPdf(fill.getId()).orElseThrow();
        assertEquals("%PDF", new String(pdf, 0, 4));

        // The public DigitalMediaController download refuses both the PDF and the template.
        assertTrue(
                reportMediaRegistry.isRestricted(
                        fill.getDigitalMediaId(), ReportMediaRegistry.FILL_FILE_NAME));
        assertTrue(
                reportMediaRegistry.isRestricted(
                        (int) report.getDigitalMediaId(), ReportMediaRegistry.TEMPLATE_FILE_NAME));
        assertTrue(
                digitalMediaBO
                        .resolveDownload(
                                DigitalMediaEncodingUtil.getEncodedId(
                                        fill.getDigitalMediaId(),
                                        ReportMediaRegistry.FILL_FILE_NAME),
                                null)
                        .isEmpty());

        // Other libraries see neither the template nor its fills.
        SchemaThreadLocal.setSchema("another_library");
        assertTrue(reportFillService.getReportFillPdf(fill.getId()).isEmpty());
        assertThrows(
                ReportException.class,
                () -> reportFillService.createReportFill(report.getId(), Map.of("nome", "x")));
    }

    /** Compiles without the upload validator, to test the fill sandbox on its own. */
    private static JasperReport compileUnchecked(String query) throws Exception {
        return JasperCompileManager.compileReport(
                new ByteArrayInputStream(template(query).getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void fill_runsTheQueryReadOnly() throws Exception {
        SchemaThreadLocal.setSchema("single");

        Report report = upload("SELECT 'a' AS valor");
        String writingQuery =
                "WITH removed AS (DELETE FROM global.report RETURNING id)"
                        + " SELECT count(*)::text AS valor FROM removed";

        // The upload validator refuses the query; the read-only transaction is the second line.
        assertThrows(ReportException.class, () -> upload(writingQuery));

        JasperReport jasperReport = compileUnchecked(writingQuery);

        ReportException exception =
                assertThrows(
                        ReportException.class,
                        () -> reportFillService.fill(jasperReport, Map.of()));

        // The user sees a generic message; the database's own is only in the logged cause.
        assertEquals(ReportFillService.FAILURE_MESSAGE, exception.getMessage());
        assertTrue(
                ExceptionUtils.getRootCauseMessage(exception).contains("read-only transaction"),
                ExceptionUtils.getRootCauseMessage(exception));
        assertTrue(reportRepository.findById(report.getId()).isPresent());
    }

    @Test
    void fill_undoesSessionSettingsMadeByTheQuery() throws Exception {
        SchemaThreadLocal.setSchema("single");

        String settingQuery =
                "SELECT set_config('application_name', 'changed-by-report', false) AS valor";

        assertThrows(ReportException.class, () -> upload(settingQuery));

        reportFillService.fill(compileUnchecked(settingQuery), Map.of());

        for (int i = 0; i < 5; i++) {
            try (var connection = dataSource.getConnection();
                    var statement = connection.createStatement();
                    var rs = statement.executeQuery("SHOW application_name")) {
                assertTrue(rs.next());
                assertNotEquals("changed-by-report", rs.getString(1));
            }
        }
    }

    @Test
    void createReportFill_refusesBuiltInParameters() throws Exception {
        SchemaThreadLocal.setSchema("single");

        Report report = upload("SELECT 'a' AS valor");

        assertThrows(
                ReportException.class,
                () ->
                        reportFillService.createReportFill(
                                report.getId(), Map.of("REPORT_MAX_COUNT", "100000000")));
    }

    @Test
    void fill_refusesAPdfLargerThanTheLimit() throws Exception {
        SchemaThreadLocal.setSchema("single");

        JasperReport jasperReport =
                compileUnchecked("SELECT g::text AS valor FROM generate_series(1, 200) AS g(n)");

        assertTrue(reportFillService.fill(jasperReport, Map.of()).length > 1024);

        reportFillService.setMaxPdfBytes(1024);

        try {
            ReportException exception =
                    assertThrows(
                            ReportException.class,
                            () -> reportFillService.fill(jasperReport, Map.of()));

            assertEquals(ReportFillService.TOO_LARGE_MESSAGE, exception.getMessage());
        } finally {
            reportFillService.setMaxPdfBytes(ReportFillService.MAX_PDF_BYTES);
        }
    }

    @Test
    void fill_refusesMoreConcurrentFillsThanTheLibraryLimit() throws Exception {
        SchemaThreadLocal.setSchema("single");

        Report report = upload("SELECT 'a' AS valor");
        JasperReport slow = compileUnchecked("SELECT pg_sleep(3)::text AS valor");
        JasperReport quick = compileUnchecked("SELECT 'a' AS valor");

        ExecutorService executor =
                Executors.newFixedThreadPool(ReportFillService.MAX_CONCURRENT_FILLS_PER_LIBRARY);

        try {
            List<Future<byte[]>> running = new ArrayList<>();

            for (int i = 0; i < ReportFillService.MAX_CONCURRENT_FILLS_PER_LIBRARY; i++) {
                running.add(
                        executor.submit(
                                () -> {
                                    SchemaThreadLocal.setSchema("single");

                                    return reportFillService.fill(slow, Map.of());
                                }));
            }

            awaitRunningSleeps(ReportFillService.MAX_CONCURRENT_FILLS_PER_LIBRARY);

            ReportException exception =
                    assertThrows(
                            ReportException.class, () -> reportFillService.fill(quick, Map.of()));

            assertEquals(ReportFillService.BUSY_MESSAGE, exception.getMessage());

            // A request for a stored template is refused before its template is compiled.
            ReportException busy =
                    assertThrows(
                            ReportException.class,
                            () -> reportFillService.createReportFill(report.getId(), Map.of()));

            assertEquals(ReportFillService.BUSY_MESSAGE, busy.getMessage());

            for (Future<byte[]> fill : running) {
                assertTrue(fill.get(30, TimeUnit.SECONDS).length > 0);
            }

            // The slots are released once the fills end.
            assertTrue(reportFillService.fill(quick, Map.of()).length > 0);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void failure_reportsTimeoutsWithoutTheDatabaseMessage() {
        ReportException exception =
                ReportFillService.failure(
                        new JRException(
                                new SQLException(
                                        "ERROR: canceling statement due to statement timeout",
                                        "57014")));

        assertEquals(ReportFillService.TIMEOUT_MESSAGE, exception.getMessage());
    }

    private void awaitRunningSleeps(int count) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);

        while (System.nanoTime() < deadline) {
            try (var connection = dataSource.getConnection();
                    var statement = connection.createStatement();
                    var rs =
                            statement.executeQuery(
                                    "SELECT count(*) FROM pg_stat_activity"
                                            + " WHERE state = 'active'"
                                            + " AND query LIKE 'SELECT pg_sleep(3)%'")) {
                rs.next();

                if (rs.getInt(1) >= count) {
                    return;
                }
            }

            Thread.sleep(50);
        }

        fail("The slow fills did not start");
    }

    @Test
    void fill_loadsNoFontNamedInStyledText() throws Exception {
        SchemaThreadLocal.setSchema("single");

        AtomicInteger requests = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/",
                exchange -> {
                    requests.incrementAndGet();
                    exchange.sendResponseHeaders(404, -1);
                    exchange.close();
                });
        server.start();

        try {
            String location = "http://127.0.0.1:" + server.getAddress().getPort() + "/font.ttf";
            // The styled text comes from the data, as a catalog field could.
            String jrxml =
                    template("SELECT '<style pdfFontName=\"" + location + "\">x</style>' AS valor")
                            .replace(
                                    "<element kind=\"textField\"",
                                    "<element kind=\"textField\" markup=\"styled\"");

            JasperReport jasperReport =
                    JasperCompileManager.compileReport(
                            new ByteArrayInputStream(jrxml.getBytes(StandardCharsets.UTF_8)));

            // The named font is dropped: the PDF is generated with the default font.
            assertTrue(reportFillService.fill(jasperReport, Map.of()).length > 0);
            assertEquals(0, requests.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void fill_printsBoldAndItalicTextWithTheBuiltInVariants() throws Exception {
        SchemaThreadLocal.setSchema("single");

        String[] styles = {"", "bold=\"true\"", "italic=\"true\"", "bold=\"true\" italic=\"true\""};
        String[] texts = {"normal", "negrito", "italico", "ambos"};
        StringBuilder elements = new StringBuilder();

        for (int i = 0; i < styles.length; i++) {
            elements.append(
                    """
                    <element kind="staticText" x="0" y="%d" width="200" height="20" %s>
                        <text><![CDATA[%s]]></text>
                    </element>
                    """
                            .formatted(i * 20, styles[i], texts[i]));
        }

        String jrxml =
                template("SELECT 'a' AS valor")
                        .replace(
                                "<detail>",
                                "<title height=\"80\">" + elements + "</title>\n    <detail>");

        Map<String, String> fonts = fontsByText(fillUnchecked(jrxml));

        assertEquals("Helvetica", fonts.get("normal"));
        assertEquals("Helvetica-Bold", fonts.get("negrito"));
        assertEquals("Helvetica-Oblique", fonts.get("italico"));
        assertEquals("Helvetica-BoldOblique", fonts.get("ambos"));
    }

    @Test
    void fill_printsBoldRunsOfStyledText() throws Exception {
        SchemaThreadLocal.setSchema("single");

        String jrxml =
                template(
                                "SELECT 'normal<b>negrito</b>"
                                        + "<style pdfFontName=\"Times-Roman\" isBold=\"true\">"
                                        + "escolhida</style>"
                                        + "<style pdfFontName=\"/tmp/none.ttf\" isBold=\"true\">"
                                        + "recusada</style>' AS valor")
                        .replace(
                                "<element kind=\"textField\"",
                                "<element kind=\"textField\" markup=\"styled\"");

        Map<String, String> fonts = fontsByText(fillUnchecked(jrxml));

        assertEquals("Helvetica", fonts.get("normal"));
        assertEquals("Helvetica-Bold", fonts.get("negrito"));
        // A built-in font chosen by name is kept; any other is replaced by the default one.
        assertEquals("Times-Roman", fonts.get("escolhida"));
        assertEquals("Helvetica-Bold", fonts.get("recusada"));
    }

    private byte[] fillUnchecked(String jrxml) throws Exception {
        return reportFillService.fill(
                JasperCompileManager.compileReport(
                        new ByteArrayInputStream(jrxml.getBytes(StandardCharsets.UTF_8))),
                Map.of());
    }

    /** The PDF font of each text shown on the first page. */
    private static Map<String, String> fontsByText(byte[] pdf) throws Exception {
        PdfReader reader = new PdfReader(pdf);
        PdfDictionary fonts =
                reader.getPageN(1).getAsDict(PdfName.RESOURCES).getAsDict(PdfName.FONT);
        String content = new String(reader.getPageContent(1), StandardCharsets.ISO_8859_1);
        Matcher matcher =
                Pattern.compile("/(\\S+) [\\d.]+ Tf|\\(([^)]*)\\)\\s*Tj").matcher(content);
        Map<String, String> fontsByText = new HashMap<>();
        String font = null;

        while (matcher.find()) {
            if (matcher.group(1) != null) {
                font =
                        PdfName.decodeName(
                                fonts.getAsDict(new PdfName(matcher.group(1)))
                                        .getAsName(PdfName.BASEFONT)
                                        .toString());
            } else {
                fontsByText.put(matcher.group(2), font);
            }
        }

        return fontsByText;
    }

    /** A report that prints every row of its main query and then the number of rows. */
    private static JasperReport listing(int rows) throws Exception {
        String jrxml =
                template("SELECT 'a' AS valor FROM generate_series(1, %d)".formatted(rows))
                        .replace(
                                "</detail>",
                                """
                                </detail>
                                <summary height="20">
                                    <element kind="textField" x="0" y="0" width="555" height="20">
                                        <expression><![CDATA["total=" + $V{REPORT_COUNT}]]></expression>
                                    </element>
                                </summary>
                                """);

        return compile(jrxml);
    }

    /** A report whose only data is a crosstab that counts the rows of a sub-dataset. */
    private static JasperReport crosstab(int rows) throws Exception {
        String jrxml =
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <jasperReport name="crosstab" whenNoDataType="AllSectionsNoDetail" pageWidth="595" pageHeight="842" columnWidth="555" leftMargin="20" rightMargin="20" topMargin="20" bottomMargin="20">
                    <dataset name="sub">
                        <query language="sql"><![CDATA[SELECT 'a' AS k, 1 AS n FROM generate_series(1, %d)]]></query>
                        <field name="k" class="java.lang.String"/>
                        <field name="n" class="java.lang.Integer"/>
                    </dataset>
                    <summary height="50">
                        <element kind="crosstab" x="0" y="0" width="200" height="50">
                            <dataset>
                                <datasetRun subDataset="sub">
                                    <connectionExpression><![CDATA[$P{REPORT_CONNECTION}]]></connectionExpression>
                                </datasetRun>
                            </dataset>
                            <rowGroup name="k" width="50">
                                <bucket class="java.lang.String">
                                    <expression><![CDATA[$F{k}]]></expression>
                                </bucket>
                            </rowGroup>
                            <columnGroup name="c" height="20">
                                <bucket class="java.lang.String">
                                    <expression><![CDATA[$F{k}]]></expression>
                                </bucket>
                            </columnGroup>
                            <measure name="total" calculation="Sum" class="java.lang.Integer">
                                <expression><![CDATA[$F{n}]]></expression>
                            </measure>
                            <cell width="100" height="20">
                                <contents>
                                    <element kind="textField" x="0" y="0" width="100" height="20">
                                        <expression><![CDATA["total=" + $V{total}]]></expression>
                                    </element>
                                </contents>
                            </cell>
                        </element>
                    </summary>
                </jasperReport>
                """
                        .formatted(rows);

        return compile(jrxml);
    }

    private static JasperReport compile(String jrxml) throws JRException {
        return JasperCompileManager.compileReport(
                new ByteArrayInputStream(jrxml.getBytes(StandardCharsets.UTF_8)));
    }

    private void assertPrintsTotal(int total, JasperReport jasperReport) throws Exception {
        PdfReader pdf = new PdfReader(reportFillService.fill(jasperReport, Map.of()));

        // Jasper writes the built-in font's text as plain strings in the page content.
        String lastPage =
                new String(pdf.getPageContent(pdf.getNumberOfPages()), StandardCharsets.ISO_8859_1);

        assertTrue(lastPage.contains("total=" + total + ")"), lastPage);
    }

    @Test
    void fill_printsEveryRowOfTheMainQueryUpToTheLimit() throws Exception {
        SchemaThreadLocal.setSchema("single");

        for (int rows : List.of(MAX_RECORDS - 1, MAX_RECORDS)) {
            assertPrintsTotal(rows, listing(rows));
        }
    }

    @Test
    void fill_countsEveryRowOfASubDatasetUpToTheLimit() throws Exception {
        SchemaThreadLocal.setSchema("single");

        for (int rows : List.of(MAX_RECORDS - 1, MAX_RECORDS)) {
            assertPrintsTotal(rows, crosstab(rows));
        }
    }

    private void assertRefusedForTooManyRows(JasperReport jasperReport) {
        ReportException exception =
                assertThrows(
                        ReportException.class,
                        () -> reportFillService.fill(jasperReport, Map.of()));

        assertEquals(ReportFillService.TOO_MANY_ROWS_MESSAGE, exception.getMessage());
    }

    @Test
    void fill_refusesAMainQueryOverTheRowLimit() throws Exception {
        SchemaThreadLocal.setSchema("single");

        assertRefusedForTooManyRows(listing(MAX_RECORDS + 1));
    }

    @Test
    void fill_refusesASubDatasetQueryOverTheRowLimit() throws Exception {
        SchemaThreadLocal.setSchema("single");

        assertRefusedForTooManyRows(crosstab(MAX_RECORDS + 1));
    }

    @Test
    void reportMediaArePrivateByNameWithoutAnyRecord() {
        SchemaThreadLocal.setSchema("single");

        // A PDF whose fill was never recorded, as when its template is deleted meanwhile.
        int orphan =
                digitalMediaDAO.save(
                        new MemoryFile(
                                ReportMediaRegistry.FILL_FILE_NAME,
                                "application/pdf",
                                4,
                                new ByteArrayInputStream("%PDF".getBytes())));

        assertTrue(reportMediaRegistry.isRestricted(orphan, ReportMediaRegistry.FILL_FILE_NAME));
        assertTrue(
                digitalMediaBO
                        .resolveDownload(
                                DigitalMediaEncodingUtil.getEncodedId(
                                        orphan, ReportMediaRegistry.FILL_FILE_NAME),
                                null)
                        .isEmpty());

        // Other media, under any other name, stay public.
        assertFalse(reportMediaRegistry.isRestricted(orphan, "capa.pdf"));
    }

    @Test
    void legacyReportMediaArePrivateOnlyUnderTheirOldNames() throws Exception {
        SchemaThreadLocal.setSchema("single");

        // Records from before uploads required a library, pointing at media 9001 and 9002.
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.executeUpdate(
                    "INSERT INTO global.report (id, name, description, schema, digital_media_id)"
                            + " VALUES (9000, 'Legado', '', NULL, 9001)");
            statement.executeUpdate(
                    "INSERT INTO global.report_fill (report_id, digital_media_id)"
                            + " VALUES (9000, 9002)");
        }

        assertTrue(
                reportMediaRegistry.isRestricted(
                        9001, ReportMediaRegistry.LEGACY_TEMPLATE_FILE_NAME));
        assertTrue(
                reportMediaRegistry.isRestricted(9002, ReportMediaRegistry.LEGACY_FILL_FILE_NAME));

        // Media of another library with the same ids, under other names, stay public.
        assertFalse(reportMediaRegistry.isRestricted(9001, "capa.jpg"));
        assertFalse(reportMediaRegistry.isRestricted(9002, "catalogo.pdf"));

        // An old name alone restricts nothing without a record.
        int upload =
                digitalMediaDAO.save(
                        new MemoryFile(
                                ReportMediaRegistry.LEGACY_FILL_FILE_NAME,
                                "application/pdf",
                                4,
                                new ByteArrayInputStream("%PDF".getBytes())));

        assertFalse(
                reportMediaRegistry.isRestricted(
                        upload, ReportMediaRegistry.LEGACY_FILL_FILE_NAME));
    }

    @Test
    void deletingALegacyReportKeepsItsMediaPrivateUntilTheyAreDeleted() throws Exception {
        SchemaThreadLocal.setSchema("single");

        Report report = upload("SELECT 'a' AS valor");
        ReportFill fill = reportFillService.createReportFill(report.getId(), Map.of());
        int templateMediaId = (int) report.getDigitalMediaId();
        int fillMediaId = fill.getDigitalMediaId();

        // As stored before the reserved names.
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.executeUpdate(
                    "UPDATE single.digital_media SET name = 'report.jrxml' WHERE id = "
                            + templateMediaId);
            statement.executeUpdate(
                    "UPDATE single.digital_media SET name = 'report.pdf' WHERE id = "
                            + fillMediaId);
        }

        // The records are gone, as when deleting the media fails afterwards.
        reportRepository.deleteById(report.getId());

        // A download that read the old names before the deletion committed is refused too.
        assertTrue(
                reportMediaRegistry.isRestricted(
                        templateMediaId, ReportMediaRegistry.LEGACY_TEMPLATE_FILE_NAME));
        assertTrue(
                reportMediaRegistry.isRestricted(
                        fillMediaId, ReportMediaRegistry.LEGACY_FILL_FILE_NAME));

        assertTrue(
                digitalMediaDAO
                        .find(
                                templateMediaId,
                                ReportMediaRegistry.RESERVED_LEGACY_TEMPLATE_FILE_NAME)
                        .isPresent());
        assertTrue(
                digitalMediaDAO
                        .find(fillMediaId, ReportMediaRegistry.RESERVED_LEGACY_FILL_FILE_NAME)
                        .isPresent());
        assertTrue(
                digitalMediaBO
                        .resolveDownload(
                                DigitalMediaEncodingUtil.getEncodedId(
                                        fillMediaId,
                                        ReportMediaRegistry.RESERVED_LEGACY_FILL_FILE_NAME),
                                null)
                        .isEmpty());
        assertTrue(
                digitalMediaBO
                        .resolveDownload(
                                DigitalMediaEncodingUtil.getEncodedId(
                                        templateMediaId,
                                        ReportMediaRegistry.RESERVED_LEGACY_TEMPLATE_FILE_NAME),
                                null)
                        .isEmpty());
    }

    @Test
    void onlyPdfsWhoseLibraryIsKnownAreServed() throws Exception {
        SchemaThreadLocal.setSchema("single");

        Report report = upload("SELECT 'a' AS valor");
        ReportFill renamed = reportFillService.createReportFill(report.getId(), Map.of());
        ReportFill shared = reportFillService.createReportFill(report.getId(), Map.of());
        ReportFill current = reportFillService.createReportFill(report.getId(), Map.of());

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            // Renamed by the upgrade: generated before this version, maybe in another library.
            statement.executeUpdate(
                    "UPDATE single.digital_media SET name = '"
                            + ReportMediaRegistry.RESERVED_LEGACY_FILL_FILE_NAME
                            + "' WHERE id = "
                            + renamed.getDigitalMediaId());
            // A fill generated before this version in another library, whose PDF has the id of
            // this one's there.
            statement.executeUpdate(
                    "INSERT INTO global.report_fill (report_id, digital_media_id) VALUES ("
                            + report.getId()
                            + ", "
                            + shared.getDigitalMediaId()
                            + ")");
        }

        assertTrue(reportFillService.getReportFillPdf(renamed.getId()).isEmpty());
        assertTrue(reportFillService.getReportFillPdf(shared.getId()).isEmpty());
        assertTrue(
                reportMediaRegistry.isRestricted(
                        renamed.getDigitalMediaId(),
                        ReportMediaRegistry.RESERVED_LEGACY_FILL_FILE_NAME));

        byte[] pdf = reportFillService.getReportFillPdf(current.getId()).orElseThrow();

        assertEquals("%PDF", new String(pdf, 0, 4, StandardCharsets.US_ASCII));
    }

    @Test
    void deletingAReportDeletesOnlyFilesThisVersionStoredForIt() throws Exception {
        SchemaThreadLocal.setSchema("single");

        Report report = upload("SELECT 'a' AS valor");
        Report other = upload("SELECT 'b' AS valor");
        int templateMediaId = (int) report.getDigitalMediaId();
        int coverId = fillMediaId(report);
        int sameNameId = fillMediaId(report);
        int sharedId = fillMediaId(report);
        int legacyId = fillMediaId(report);
        int currentId = fillMediaId(report);
        // An upload named like a generated PDF, whose id a fill of this report points at, as when
        // that PDF was generated in another library before reports were scoped to libraries.
        MemoryFile namedLikeAFill =
                new MemoryFile(
                        ReportMediaRegistry.FILL_FILE_NAME,
                        "application/pdf",
                        1,
                        new ByteArrayInputStream(new byte[] {1}));
        int uploadId = digitalMediaBO.save(namedLikeAFill);

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            // Before reports were scoped to libraries, these two PDFs were generated from another
            // library. Here their ids belong to an unrelated cover and to an unrelated upload that
            // happens to have the old PDF name.
            statement.execute("DROP SCHEMA IF EXISTS legacy_other_library CASCADE");
            statement.execute("CREATE SCHEMA legacy_other_library");
            statement.execute(
                    "CREATE TABLE legacy_other_library.digital_media"
                            + " (id integer, name character varying)");
            statement.executeUpdate(
                    "INSERT INTO legacy_other_library.digital_media VALUES ("
                            + coverId
                            + ", 'report.pdf'), ("
                            + sameNameId
                            + ", 'report.pdf'), ("
                            // Unrelated uploads with the ids of files this version stored.
                            + currentId
                            + ", 'report.pdf'), ("
                            + templateMediaId
                            + ", 'report.jrxml')");
            statement.executeUpdate(
                    "UPDATE single.digital_media SET name = 'capa.jpg' WHERE id = " + coverId);
            statement.executeUpdate(
                    "UPDATE single.digital_media SET name = 'report.pdf' WHERE id = " + sameNameId);
            // Another report's fill points at this id too.
            statement.executeUpdate(
                    "INSERT INTO global.report_fill (report_id, digital_media_id) VALUES ("
                            + other.getId()
                            + ", "
                            + sharedId
                            + ")");
            statement.executeUpdate(
                    "INSERT INTO global.report_fill (report_id, digital_media_id) VALUES ("
                            + report.getId()
                            + ", "
                            + uploadId
                            + ")");
            // A PDF of this report, stored before the reserved names.
            statement.executeUpdate(
                    "UPDATE single.digital_media SET name = 'report.pdf' WHERE id = " + legacyId);
        }

        try {
            reportService.deleteReport(report.getId());

            assertTrue(digitalMediaDAO.find(coverId, "capa.jpg").isPresent());
            assertTrue(digitalMediaDAO.find(uploadId, namedLikeAFill.getName()).isPresent());
            assertEquals("upload-" + ReportMediaRegistry.FILL_FILE_NAME, namedLikeAFill.getName());
            assertTrue(
                    digitalMediaDAO
                            .find(sameNameId, ReportMediaRegistry.RESERVED_LEGACY_FILL_FILE_NAME)
                            .isPresent());
            assertTrue(
                    digitalMediaDAO.find(sharedId, ReportMediaRegistry.FILL_FILE_NAME).isPresent());
            // Legacy files are kept, private: whose they are is not known for sure.
            assertTrue(
                    digitalMediaDAO
                            .find(legacyId, ReportMediaRegistry.RESERVED_LEGACY_FILL_FILE_NAME)
                            .isPresent());
            assertTrue(
                    digitalMediaDAO.find(currentId, ReportMediaRegistry.FILL_FILE_NAME).isEmpty());
            assertTrue(
                    digitalMediaDAO
                            .find(templateMediaId, ReportMediaRegistry.TEMPLATE_FILE_NAME)
                            .isEmpty());

            // The other library's PDFs stay private without the deleted fill records. Files with
            // the ids of files this version stored are unrelated, and are left alone.
            Map<Integer, String> otherLibrary = new HashMap<>();

            try (Connection connection = dataSource.getConnection();
                    Statement statement = connection.createStatement();
                    ResultSet rs =
                            statement.executeQuery(
                                    "SELECT id, name FROM legacy_other_library.digital_media")) {
                while (rs.next()) {
                    otherLibrary.put(rs.getInt(1), rs.getString(2));
                }
            }

            assertEquals(
                    Map.of(
                            coverId,
                            ReportMediaRegistry.RESERVED_LEGACY_FILL_FILE_NAME,
                            sameNameId,
                            ReportMediaRegistry.RESERVED_LEGACY_FILL_FILE_NAME,
                            currentId,
                            "report.pdf",
                            templateMediaId,
                            "report.jrxml"),
                    otherLibrary);
        } finally {
            try (Connection connection = dataSource.getConnection();
                    Statement statement = connection.createStatement()) {
                statement.execute("DROP SCHEMA legacy_other_library CASCADE");
            }
        }
    }

    private int fillMediaId(Report report) throws Exception {
        return reportFillService.createReportFill(report.getId(), Map.of()).getDigitalMediaId();
    }

    @Test
    void aDirectDownloadOverlappingALegacyReportDeletionSignsNothing() throws Exception {
        SchemaThreadLocal.setSchema("single");

        Report report = upload("SELECT 'a' AS valor");
        ReportFill fill = reportFillService.createReportFill(report.getId(), Map.of());
        int fillMediaId = fill.getDigitalMediaId();

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.executeUpdate(
                    "UPDATE single.digital_media SET name = 'report.pdf' WHERE id = "
                            + fillMediaId);
        }

        // The download reads the media under its old name; the deletion commits before the
        // download asks whether that media is restricted.
        DigitalMediaBO directDownloads = new DigitalMediaBO();
        DirectMediaStore store = mock(DirectMediaStore.class);
        directDownloads.setDigitalMediaDAO(digitalMediaDAO);
        directDownloads.setDirectMediaStore(store);
        directDownloads.setRestrictedMediaRegistry(
                (mediaId, name) -> {
                    reportRepository.deleteById(report.getId());

                    return reportMediaRegistry.isRestricted(mediaId, name);
                });

        assertTrue(
                directDownloads
                        .resolveDownload(
                                DigitalMediaEncodingUtil.getEncodedId(
                                        fillMediaId, ReportMediaRegistry.LEGACY_FILL_FILE_NAME),
                                null)
                        .isEmpty());
        verify(store, never()).presignDownload(any(), anyString(), anyString());
    }
}
