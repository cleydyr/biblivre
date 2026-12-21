package biblivre.administration.reports.v2.service;

import static org.junit.jupiter.api.Assertions.*;

import biblivre.AbstractContainerDatabaseTest;
import biblivre.TestDatasourceConfiguration;
import biblivre.administration.reports.v2.exception.ReportException;
import biblivre.administration.reports.v2.model.Report;
import biblivre.administration.reports.v2.model.ReportFill;
import biblivre.administration.reports.v2.persistence.ReportMediaRegistry;
import biblivre.administration.reports.v2.persistence.ReportRepository;
import biblivre.core.SchemaThreadLocal;
import biblivre.digitalmedia.BaseDigitalMediaDAO;
import biblivre.digitalmedia.DigitalMediaBO;
import biblivre.digitalmedia.DigitalMediaEncodingUtil;
import java.io.ByteArrayInputStream;
import java.util.Map;
import javax.sql.DataSource;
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
                <jasperReport xmlns="http://jasperreports.sourceforge.net/jasperreports" name="fill" pageWidth="595" pageHeight="842" columnWidth="555" leftMargin="20" rightMargin="20" topMargin="20" bottomMargin="20">
                    <parameter name="nome" class="java.lang.String"/>
                    <queryString><![CDATA[%s]]></queryString>
                    <field name="valor" class="java.lang.String"/>
                    <detail>
                        <band height="20">
                            <textField>
                                <reportElement x="0" y="0" width="555" height="20"/>
                                <textFieldExpression><![CDATA[$F{valor}]]></textFieldExpression>
                            </textField>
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
    void createReportFill_generatesAPdfOnlyTheFillApiServes() throws Exception {
        SchemaThreadLocal.setSchema("single");

        Report report = upload("SELECT $P{nome}::text AS valor");

        ReportFill fill = reportFillService.createReportFill(report.getId(), Map.of("nome", "x"));

        byte[] pdf = reportFillService.getReportFillPdf(fill.getId()).orElseThrow();
        assertEquals("%PDF", new String(pdf, 0, 4));

        // The public DigitalMediaController download refuses both the PDF and the template.
        assertTrue(reportMediaRegistry.isRestricted(fill.getDigitalMediaId()));
        assertTrue(reportMediaRegistry.isRestricted((int) report.getDigitalMediaId()));
        assertTrue(
                digitalMediaBO
                        .resolveDownload(
                                DigitalMediaEncodingUtil.getEncodedId(
                                        fill.getDigitalMediaId(), "report.pdf"),
                                null)
                        .isEmpty());

        // Other libraries see neither the template nor its fills.
        SchemaThreadLocal.setSchema("another_library");
        assertTrue(reportFillService.getReportFillPdf(fill.getId()).isEmpty());
        assertThrows(
                ReportException.class,
                () -> reportFillService.createReportFill(report.getId(), Map.of("nome", "x")));
    }

    @Test
    void createReportFill_runsTheQueryReadOnly() throws Exception {
        SchemaThreadLocal.setSchema("single");

        // Passes the validator (it is a WITH query) but writes: the read-only transaction refuses.
        Report report =
                upload(
                        "WITH removed AS (DELETE FROM global.report RETURNING id)"
                                + " SELECT count(*)::text AS valor FROM removed");

        ReportException exception =
                assertThrows(
                        ReportException.class,
                        () -> reportFillService.createReportFill(report.getId(), Map.of()));

        assertTrue(
                exception.getMessage().contains("read-only transaction"), exception.getMessage());
        assertTrue(reportRepository.findById(report.getId()).isPresent());
    }

    @Test
    void createReportFill_undoesSessionSettingsMadeByTheQuery() throws Exception {
        SchemaThreadLocal.setSchema("single");

        Report report =
                upload(
                        "SELECT set_config('application_name', 'changed-by-report', false) AS valor");

        reportFillService.createReportFill(report.getId(), Map.of());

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
}
