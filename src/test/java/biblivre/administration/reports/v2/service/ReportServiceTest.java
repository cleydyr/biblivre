package biblivre.administration.reports.v2.service;

import static org.junit.jupiter.api.Assertions.*;

import biblivre.AbstractContainerDatabaseTest;
import biblivre.TestDatasourceConfiguration;
import biblivre.administration.reports.v2.exception.ReportException;
import biblivre.administration.reports.v2.model.Report;
import biblivre.administration.reports.v2.model.ReportParameter;
import biblivre.administration.reports.v2.persistence.ReportMediaRegistry;
import biblivre.administration.reports.v2.persistence.ReportRepository;
import biblivre.core.SchemaThreadLocal;
import biblivre.digitalmedia.BaseDigitalMediaDAO;
import java.io.ByteArrayInputStream;
import java.util.List;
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
class ReportServiceTest extends AbstractContainerDatabaseTest {

    @Autowired private ReportService reportService;

    @Autowired private ReportRepository reportRepository;

    @Autowired private BaseDigitalMediaDAO digitalMediaDAO;

    private static final String jrxmlWithParameters =
            """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <jasperReport name="parameterizedReport" pageWidth="595" pageHeight="842" columnWidth="555" leftMargin="20" rightMargin="20" topMargin="20" bottomMargin="20" uuid="a1a1a1a1-a1a1-a1a1-a1a1-a1a1a1a1a1a1">
                        <parameter name="dataInicio" class="java.time.LocalDate">
                            <description><![CDATA[Data inicial]]></description>
                        </parameter>
                        <parameter name="ativo" class="java.lang.Boolean">
                            <description><![CDATA[Registros ativos]]></description>
                        </parameter>
                        <query language="sql"><![CDATA[]]></query>
                        <title height="79" splitType="Stretch">
                            <element kind="staticText" uuid="b2b2b2b2-b2b2-b2b2-b2b2-b2b2b2b2b2b2" x="0" y="0" width="555" height="30" hTextAlign="Center" vTextAlign="Middle">
                                <text><![CDATA[Report Title]]></text>
                            </element>
                        </title>
                    </jasperReport>
                    """;

    @AfterEach
    void cleanUp() {
        SchemaThreadLocal.setSchema("single");

        reportRepository.deleteAll();

        for (var media : digitalMediaDAO.list()) {
            digitalMediaDAO.delete(media.getId());
        }
    }

    @Test
    void compileReportTemplate_extractsAndPersistsParameters() throws Exception {
        SchemaThreadLocal.setSchema("single");

        Report report =
                reportService.compileReportTemplate(
                        "Parameterized report",
                        "Report with parameters",
                        new ByteArrayInputStream(jrxmlWithParameters.getBytes()),
                        jrxmlWithParameters.length());

        assertNotEquals(0, report.getId());
        assertEquals("Parameterized report", report.getName());
        assertEquals(2, report.getParameters().size());

        List<ReportParameter> parameters = report.getParameters().stream().toList();

        ReportParameter startDate =
                parameters.stream()
                        .filter(parameter -> "dataInicio".equals(parameter.getName()))
                        .findFirst()
                        .orElseThrow();

        assertEquals("java.time.LocalDate", startDate.getType());
        assertEquals("Data inicial", startDate.getDescription());

        ReportParameter active =
                parameters.stream()
                        .filter(parameter -> "ativo".equals(parameter.getName()))
                        .findFirst()
                        .orElseThrow();

        assertEquals("java.lang.Boolean", active.getType());
        assertEquals("Registros ativos", active.getDescription());

        Report persisted = reportRepository.findByIdWithParameters(report.getId()).orElseThrow();

        assertEquals(2, persisted.getParameters().size());
    }

    @Test
    void templatesBelongToTheLibraryTheyWereUploadedIn() throws Exception {
        SchemaThreadLocal.setSchema("single");

        Report report = upload();

        assertEquals(1, reportService.getReportTemplates().size());

        SchemaThreadLocal.setSchema("another_library");

        assertTrue(reportService.getReportTemplates().isEmpty());
        assertThrows(
                ReportException.class,
                () -> reportService.updateReport(report.getId(), "renamed", "d"));
        assertThrows(ReportException.class, () -> reportService.deleteReport(report.getId()));

        SchemaThreadLocal.setSchema("single");

        assertEquals(
                "Parameterized report",
                reportRepository.findById(report.getId()).orElseThrow().getName());
    }

    @Test
    void compileReportTemplate_convertsAndStoresJasperReports6Templates() throws Exception {
        SchemaThreadLocal.setSchema("single");

        byte[] jasper6;

        try (var input =
                getClass()
                        .getResourceAsStream(
                                "/biblivre/administration/reports/v2/conversion/jasper6/studio-list.jrxml")) {
            jasper6 = input.readAllBytes();
        }

        Report report =
                reportService.compileReportTemplate(
                        "Lista de obras", "", new ByteArrayInputStream(jasper6), jasper6.length);

        ReportParameter author = report.getParameters().stream().findFirst().orElseThrow();

        assertEquals("autor", author.getName());
        assertEquals("Parte do nome do autor", author.getDescription());

        var stored = new java.io.ByteArrayOutputStream();

        try (var file =
                digitalMediaDAO.load(
                        (int) report.getDigitalMediaId(), ReportMediaRegistry.TEMPLATE_FILE_NAME)) {
            file.copy(stored);
        }

        String template = stored.toString(java.nio.charset.StandardCharsets.UTF_8);

        assertFalse(template.contains("jasperreports.sourceforge.net"), template);
        assertTrue(template.contains("<element kind=\"staticText\""), template);
    }

    @Test
    void deleteReport_removesTheStoredTemplate() throws Exception {
        SchemaThreadLocal.setSchema("single");

        Report report = upload();

        int mediaId = (int) report.getDigitalMediaId();

        assertTrue(
                digitalMediaDAO.find(mediaId, ReportMediaRegistry.TEMPLATE_FILE_NAME).isPresent());

        reportService.deleteReport(report.getId());

        assertTrue(reportRepository.findById(report.getId()).isEmpty());
        assertTrue(digitalMediaDAO.find(mediaId, ReportMediaRegistry.TEMPLATE_FILE_NAME).isEmpty());
    }

    @Test
    void compileReportTemplate_storesNothingWhenTheTemplateIsRefused() {
        SchemaThreadLocal.setSchema("single");

        String unsafe =
                jrxmlWithParameters.replace(
                        "<text><![CDATA[Report Title]]></text>",
                        "<text><![CDATA[Report Title]]></text></staticText><textField>"
                                + "<reportElement x=\"0\" y=\"30\" width=\"10\" height=\"10\"/>"
                                + "<textFieldExpression><![CDATA[Runtime.getRuntime().exec(\"id\")]]>"
                                + "</textFieldExpression></textField><staticText>"
                                + "<reportElement x=\"0\" y=\"40\" width=\"1\" height=\"1\"/>"
                                + "<text><![CDATA[]]></text>");

        assertThrows(
                ReportException.class,
                () ->
                        reportService.compileReportTemplate(
                                "Unsafe",
                                "",
                                new ByteArrayInputStream(unsafe.getBytes()),
                                unsafe.length()));

        assertTrue(digitalMediaDAO.list().isEmpty());
        assertTrue(reportRepository.findAllWithParameters().isEmpty());
    }

    private Report upload() throws ReportException {
        return reportService.compileReportTemplate(
                "Parameterized report",
                "Report with parameters",
                new ByteArrayInputStream(jrxmlWithParameters.getBytes()),
                jrxmlWithParameters.length());
    }
}
