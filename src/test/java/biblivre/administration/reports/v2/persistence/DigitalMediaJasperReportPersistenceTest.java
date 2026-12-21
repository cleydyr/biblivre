package biblivre.administration.reports.v2.persistence;

import static org.junit.jupiter.api.Assertions.*;

import biblivre.AbstractContainerDatabaseTest;
import biblivre.TestDatasourceConfiguration;
import biblivre.administration.reports.v2.exception.ReportException;
import biblivre.administration.reports.v2.security.JrxmlTemplateValidator;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.file.MemoryFile;
import biblivre.digitalmedia.BaseDigitalMediaDAO;
import java.io.ByteArrayInputStream;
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
class DigitalMediaJasperReportPersistenceTest extends AbstractContainerDatabaseTest {

    @Autowired private BaseDigitalMediaDAO dao;

    private static final String minimalJrxmlReport =
            """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <jasperReport xmlns="http://jasperreports.sourceforge.net/jasperreports" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" xsi:schemaLocation="http://jasperreports.sourceforge.net/jasperreports http://jasperreports.sourceforge.net/xsd/jasperreport.xsd" name="jasperReport" pageWidth="595" pageHeight="842" columnWidth="555" leftMargin="20" rightMargin="20" topMargin="20" bottomMargin="20" uuid="f3e3f3e3-3e3e-3e3e-3e3e-3e3e3e3e3e3e">
                        <queryString>
                            <![CDATA[]]>
                        </queryString>
                        <title>
                            <band height="79" splitType="Stretch">
                                <staticText>
                                    <reportElement x="0" y="0" width="555" height="30" uuid="f3e3f3e3-3e3e-3e3e-3e3e-3e3e3e3e3e3e"/>
                                    <textElement textAlignment="Center" verticalAlignment="Middle"/>
                                    <text><![CDATA[Report Title]]></text>
                                </staticText>
                            </band>
                        </title>
                    </jasperReport>
                    """;

    @AfterEach
    void cleanUp() {
        SchemaThreadLocal.setSchema("single");

        var reports = dao.list();

        for (var jasperReport : reports) {
            dao.delete(jasperReport.getId());
        }
    }

    private DigitalMediaJasperReportPersistence persistence() {
        DigitalMediaJasperReportPersistence persistence = new DigitalMediaJasperReportPersistence();

        persistence.setDigitalMediaDAO(dao);
        persistence.setValidator(new JrxmlTemplateValidator());

        return persistence;
    }

    @Test
    void getById_compilesTheStoredSource() throws ReportException {
        SchemaThreadLocal.setSchema("single");

        DigitalMediaJasperReportPersistence persistence = persistence();

        long id = persistence.save(minimalJrxmlReport.getBytes());

        var jasperReport = persistence.getById(id);

        assertNotNull(jasperReport);
        assertEquals("jasperReport", jasperReport.getName());

        assertThrows(ReportException.class, () -> persistence.getById(0));
    }

    @Test
    void getById_refusesTemplatesStoredCompiled() {
        SchemaThreadLocal.setSchema("single");

        int legacyId =
                dao.save(
                        new MemoryFile(
                                "report.jrxml",
                                "application/octet-stream",
                                3,
                                new ByteArrayInputStream(new byte[] {1, 2, 3})));

        ReportException exception =
                assertThrows(ReportException.class, () -> persistence().getById(legacyId));

        assertTrue(exception.getMessage().contains("enviado novamente"));
    }

    @Test
    void compile_runsTheValidator() {
        String unsafe =
                minimalJrxmlReport.replace("<title>", "<import value=\"java.io.File\"/><title>");

        assertThrows(ReportException.class, () -> persistence().compile(unsafe.getBytes()));
    }
}
