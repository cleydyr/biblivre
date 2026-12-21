package biblivre.administration.reports.v2.conversion;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import biblivre.administration.reports.v2.exception.ReportException;
import biblivre.administration.reports.v2.security.JrxmlTemplateValidator;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.design.JasperDesign;
import net.sf.jasperreports.engine.xml.JRXmlLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class Jasper6JrxmlConverterTest {

    private final Jasper6JrxmlConverter converter = new Jasper6JrxmlConverter();

    private static final String JASPER6_HEADER =
            "<jasperReport xmlns=\"http://jasperreports.sourceforge.net/jasperreports\""
                    + " name=\"r\">";

    private static byte[] resource(String name) throws IOException {
        try (InputStream input =
                Jasper6JrxmlConverterTest.class.getResourceAsStream("jasper6/" + name)) {
            return input.readAllBytes();
        }
    }

    private byte[] convert(String jrxml) throws ReportException {
        return converter.convertIfJasper6(jrxml.getBytes(StandardCharsets.UTF_8));
    }

    private static String title(String elements) {
        return JASPER6_HEADER
                + "<title><band height=\"50\">"
                + elements
                + "</band></title></jasperReport>";
    }

    /**
     * Each template, converted and loaded by JasperReports 7, must describe the same report as the
     * original loaded by JasperReports 6.21.5. See {@link JasperDesignDump} for the expected dumps.
     */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "studio-list",
                "all-features",
                "deprecated-attributes",
                "groups-and-crosstab",
                "crosstab-defaults",
                "edge-cases",
                "minimal",
            })
    void convertedTemplatesDescribeTheSameReport(String name) throws Exception {
        byte[] converted = converter.convertIfJasper6(resource(name + ".jrxml"));

        JasperDesign design = JRXmlLoader.load(new ByteArrayInputStream(converted));
        String expected = new String(resource(name + ".jasper6.dump"), StandardCharsets.UTF_8);

        assertEquals(expected, JasperDesignDump.dump(design));
    }

    @Test
    void conversionIsDeterministic() throws Exception {
        byte[] template = resource("groups-and-crosstab.jrxml");

        assertArrayEquals(
                converter.convertIfJasper6(template), converter.convertIfJasper6(template));
    }

    @Test
    void leavesOtherDocumentsAlone() throws Exception {
        byte[] jasper7 = Files.readAllBytes(Path.of("e2e/fixtures/simple-report.jrxml"));

        assertSame(jasper7, converter.convertIfJasper6(jasper7));
        assertFalse(converter.isJasper6(jasper7));
        assertTrue(converter.isJasper6(resource("minimal.jrxml")));
    }

    @Test
    void convertedTemplatesPassTheValidatorAndCompile() throws Exception {
        JrxmlTemplateValidator validator = new JrxmlTemplateValidator();

        for (String name :
                new String[] {
                    "studio-list",
                    "minimal",
                    "groups-and-crosstab",
                    "all-features",
                    "crosstab-defaults"
                }) {
            JasperDesign design =
                    validator.validate(converter.convertIfJasper6(resource(name + ".jrxml")));

            assertDoesNotThrow(() -> JasperCompileManager.compileReport(design), name);
        }
    }

    @Test
    void convertedTemplatesAreStillValidated() throws Exception {
        // Valid JasperReports 6, so it converts; but custom reports may not use collections.
        byte[] converted = converter.convertIfJasper6(resource("edge-cases.jrxml"));

        ReportException refused =
                assertThrows(
                        ReportException.class,
                        () -> new JrxmlTemplateValidator().validate(converted));

        assertTrue(refused.getMessage().contains("java.util.Collection"), refused.getMessage());
    }

    @Test
    void keepsTheWhitespaceOfStaticTextAndEscapesCdata() throws Exception {
        String converted =
                new String(
                        convert(
                                title(
                                        "<staticText><reportElement x=\"0\" y=\"0\" width=\"10\""
                                                + " height=\"10\"/><text>  a ]]&gt; b  </text>"
                                                + "</staticText>")),
                        StandardCharsets.UTF_8);

        JasperDesign design =
                JRXmlLoader.load(
                        new ByteArrayInputStream(converted.getBytes(StandardCharsets.UTF_8)));
        var text = (net.sf.jasperreports.engine.JRStaticText) design.getTitle().getElements()[0];

        assertEquals("  a ]]> b  ", text.getText());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "<image><reportElement x=\"0\" y=\"0\" width=\"1\" height=\"1\"/>"
                        + "<imageExpression><![CDATA[\"logo.png\"]]></imageExpression></image>",
                "<subreport><reportElement x=\"0\" y=\"0\" width=\"1\" height=\"1\"/>"
                        + "<subreportExpression><![CDATA[\"s.jasper\"]]></subreportExpression>"
                        + "</subreport>",
                "<pieChart/>",
                "<componentElement/>",
                "<genericElement/>",
            })
    void refusesElementsCustomReportsMayNotUse(String element) {
        ReportException refused =
                assertThrows(ReportException.class, () -> convert(title(element)));

        assertTrue(refused.getMessage().contains("não é permitido"), refused.getMessage());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                JASPER6_HEADER + "<import value=\"java.io.File\"/></jasperReport>",
                JASPER6_HEADER + "<scriptlet name=\"s\" class=\"x.S\"/></jasperReport>",
                JASPER6_HEADER + "<template><![CDATA[\"s.jrtx\"]]></template></jasperReport>",
            })
    void refusesDeclarationsCustomReportsMayNotUse(String jrxml) {
        ReportException refused = assertThrows(ReportException.class, () -> convert(jrxml));

        assertTrue(refused.getMessage().contains("não é permitido"), refused.getMessage());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                // An attribute without a rule.
                "<staticText><reportElement x=\"0\" y=\"0\" width=\"1\" height=\"1\""
                        + " novidade=\"1\"/></staticText>",
                // An element without a rule.
                "<staticText><reportElement x=\"0\" y=\"0\" width=\"1\" height=\"1\">"
                        + "<styleExpression><![CDATA[null]]></styleExpression></reportElement>"
                        + "</staticText>",
                // Report fonts were removed in JasperReports 7.
                "<staticText><reportElement x=\"0\" y=\"0\" width=\"1\" height=\"1\"/>"
                        + "<textElement><font reportFont=\"f\"/></textElement></staticText>",
                // Elements from another namespace.
                "<x:extra xmlns:x=\"urn:x\"/>",
            })
    void refusesWhatItCannotConvertInsteadOfDroppingIt(String element) {
        ReportException refused =
                assertThrows(ReportException.class, () -> convert(title(element)));

        assertTrue(refused.getMessage().contains("Jaspersoft Studio 7"), refused.getMessage());
    }

    @Test
    void refusesReportsDividedInParts() {
        assertThrows(
                ReportException.class,
                () ->
                        convert(
                                JASPER6_HEADER.replace(">", " sectionType=\"Part\">")
                                        + "</jasperReport>"));
    }

    @Test
    void refusesDoctypes() {
        assertThrows(
                ReportException.class,
                () ->
                        convert(
                                "<?xml version=\"1.0\"?><!DOCTYPE jasperReport [<!ENTITY x SYSTEM"
                                        + " \"file:///etc/passwd\">]>"
                                        + JASPER6_HEADER.replace("name=\"r\"", "name=\"&x;\"")
                                        + "</jasperReport>"));
    }
}
