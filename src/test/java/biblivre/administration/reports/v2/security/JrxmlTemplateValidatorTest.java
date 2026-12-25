package biblivre.administration.reports.v2.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import biblivre.administration.reports.v2.exception.ReportException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class JrxmlTemplateValidatorTest {

    private final JrxmlTemplateValidator validator = new JrxmlTemplateValidator();

    private static final String HEADER =
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <jasperReport name="r" pageWidth="595" pageHeight="842" columnWidth="555" leftMargin="20" rightMargin="20"\
             topMargin="20" bottomMargin="20"%s>
            """;

    /** A template with a parameter, a field, the given query and a text field expression. */
    private static String template(String query, String expression) {
        return template("", "", query, expression);
    }

    private static String template(
            String rootAttributes, String extraDeclarations, String query, String expression) {
        return HEADER.formatted(rootAttributes)
                + extraDeclarations
                + """
                <parameter name="inicio" class="java.lang.String"/>
                <query language="sql"><![CDATA[%s]]></query>
                <field name="titulo" class="java.lang.String"/>
                <detail>
                    <band height="20">
                        <element kind="textField" x="0" y="0" width="555" height="20">
                            <expression><![CDATA[%s]]></expression>
                        </element>
                    </band>
                </detail>
            </jasperReport>
            """
                        .formatted(query, expression);
    }

    private void accept(String jrxml) {
        assertDoesNotThrow(() -> validator.validate(jrxml.getBytes(StandardCharsets.UTF_8)));
    }

    private ReportException refuse(String jrxml) {
        return assertThrows(
                ReportException.class,
                () -> validator.validate(jrxml.getBytes(StandardCharsets.UTF_8)));
    }

    /** The default template with {@code element} added before its text field. */
    private static String withElement(String element) {
        return template("", "$F{titulo}")
                .replace("<element kind=\"textField\"", element + "<element kind=\"textField\"");
    }

    @Test
    void acceptsTheE2eFixture() throws Exception {
        Path fixture = Path.of("e2e/fixtures/simple-report.jrxml");

        assertEquals("e2eSimpleReport", validator.validate(Files.readAllBytes(fixture)).getName());
    }

    @Test
    void refusesTheJasperReports6FormatWithAHint() {
        String legacy =
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <jasperReport xmlns="http://jasperreports.sourceforge.net/jasperreports" name="r">
                    <queryString><![CDATA[SELECT 1]]></queryString>
                </jasperReport>
                """;

        assertTrue(refuse(legacy).getMessage().contains("Jaspersoft Studio 7"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "$F{titulo}",
                "\"Título: \" + $F{titulo}",
                "$F{titulo} != null ? $F{titulo}.trim().toUpperCase() : \"-\"",
                "\"Página \" + $V{PAGE_NUMBER} + \" de \" + $V{PAGE_COUNT}",
                "$P{inicio}.length() > 0L && 1.5e3 > 0x1F",
                "$R{titulo.rotulo}",
                "'a' == 'b' || \"x\\ty\\\"\".isEmpty()",
                "-1 + ~2 > 0 && !($F{titulo} == null)",
            })
    void acceptsSafeExpressions(String expression) {
        accept(template("SELECT titulo FROM biblio_records WHERE x = $P{inicio}", expression));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "new java.io.File(\"/etc/passwd\").delete()",
                "java.lang.Runtime.getRuntime().exec(\"id\")",
                "Runtime.getRuntime()",
                "$F{titulo}.getClass().forName(\"x\")",
                "$P{REPORT_CONNECTION}.createStatement()",
                "$P{REPORT_PARAMETERS_MAP}",
                "$P{REPORT_CLASS_LOADER}",
                "\"\".getClass()",
                "$F{titulo}.trim",
                "$F{titulo}; System.exit(0)",
                "$F{titulo} /* hidden */",
                "$F{titulo} // hidden",
                "\"\\u0022 + Runtime.getRuntime() + \\u0022\"",
                "\\u0052untime.getRuntime()",
                "((java.util.function.Supplier) () -> 1).get()",
                "String::valueOf",
                "{ return 1; }",
                "@Deprecated 1",
                "Ｒuntime.getRuntime()",
                "1getClass()",
                "\"\"\"\ntext block\"\"\"",
                "\"abc $F{titulo}\"",
                "this.toString()",
                "true.toString().getBytes()",
                "$V{PAGE_NUMBER}++",
                "--$V{PAGE_NUMBER}",
                "$F{titulo} = null",
                "(Object) $F{titulo}",
                "$F{titulo} instanceof String",
                "$F{titulo}.<String>toString()",
                "new int[] {1}",
                "toString()",
                "__biblivre_reference__",
                "\"\\user\"",
                "switch (1) { default -> 1; }",
            })
    void refusesUnsafeExpressions(String expression) {
        refuse(template("", expression));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "SELECT 1",
                "  select titulo from biblio_records where a = $P{inicio};  ",
                "(SELECT 1) UNION (SELECT 2)",
                "WITH t AS (SELECT 1) SELECT * FROM t",
            })
    void acceptsSingleSelectQueries(String query) {
        accept(template(query, "$F{titulo}"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "DELETE FROM users",
                "SELECT 1; DELETE FROM users",
                "SELECT 1; COMMIT; DROP TABLE users",
                "COPY (SELECT 1) TO PROGRAM 'id'",
                "SET ROLE postgres",
                "SELECT * FROM users WHERE name = '$P!{inicio}'",
                "SELECT * FROM users WHERE $X{IN, id, inicio}",
                "SELECT * FROM users WHERE id = $P{REPORT_MAX_COUNT}",
            })
    void refusesOtherQueries(String query) {
        refuse(template(query, "$F{titulo}"));
    }

    @Test
    void refusesNonSqlQueryLanguages() {
        refuse(
                template("SELECT 1", "$F{titulo}")
                        .replace("<query language=\"sql\">", "<query language=\"xpath\">"));
    }

    @Test
    void checksTheQueriesOfSubDatasets() {
        String dataset =
                """
                <dataset name="sub">
                    <query language="sql"><![CDATA[%s]]></query>
                </dataset>
                """;

        accept(template("", dataset.formatted("SELECT 1"), "", "$F{titulo}"));
        refuse(template("", dataset.formatted("DELETE FROM users"), "", "$F{titulo}"));
    }

    @Test
    void refusesOtherExpressionLanguages() {
        refuse(template(" language=\"groovy\"", "", "", "$F{titulo}"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                " scriptletClass=\"com.example.Scriptlet\"",
                " formatFactoryClass=\"com.example.Factory\"",
                " resourceBundle=\"com.example.Bundle\"",
            })
    void refusesClassAttributes(String attribute) {
        refuse(template(attribute, "", "", "$F{titulo}"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "<import>java.io.File</import>",
                "<template><![CDATA[\"styles.jrtx\"]]></template>",
                "<scriptlet name=\"s\" class=\"com.example.Scriptlet\"/>",
                "<property name=\"net.sf.jasperreports.jdbc.query.timeout\" value=\"0\"/>",
                "<property name=\"net.sf.jasperreports.query.executer.factory.sql\""
                        + " value=\"com.example.Factory\"/>",
                "<property name=\"net.sf.jasperreports.export.pdf.icc.profile.path\""
                        + " value=\"/etc/passwd\"/>",
                "<parameter name=\"REPORT_CONNECTION\" class=\"java.sql.Connection\"/>",
                "<parameter name=\"arquivo\" class=\"java.io.File\"/>",
                "<parameter name=\"lista\" class=\"java.util.List\""
                        + " nestedType=\"java.lang.String\"/>",
                "<field name=\"x\" class=\"com.example.Gadget\"/>",
                "<variable name=\"v\" class=\"java.lang.Integer\""
                        + " incrementerFactoryClass=\"com.example.Factory\"/>",
                "<style name=\"s\" pdfFontName=\"/etc/passwd\"/>",
            })
    void refusesDangerousDeclarations(String declaration) {
        refuse(template("", declaration, "", "$F{titulo}"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "image",
                "subreport",
                "chart",
                "component",
                "generic",
                "list",
            })
    void refusesElementsThatLoadFilesOrClasses(String kind) {
        refuse(
                withElement(
                        """
                        <element kind="%s" x="0" y="0" width="10" height="10">
                            <expression><![CDATA["http://169.254.169.254/"]]></expression>
                        </element>
                        """
                                .formatted(kind)));
    }

    @Test
    void acceptsLayoutElements() {
        accept(
                withElement(
                        """
                        <element kind="frame" x="0" y="0" width="100" height="20">
                            <element kind="staticText" x="0" y="0" width="10" height="10">
                                <text><![CDATA[x]]></text>
                            </element>
                            <element kind="line" x="0" y="0" width="10" height="1"/>
                        </element>
                        <element kind="rectangle" x="0" y="0" width="10" height="10"/>
                        <element kind="elementGroup">
                            <element kind="ellipse" x="0" y="0" width="10" height="10"/>
                        </element>
                        """));
    }

    @Test
    void refusesImagesInsideElementGroups() {
        refuse(
                withElement(
                        """
                        <element kind="elementGroup">
                            <element kind="image" x="0" y="0" width="10" height="10">
                                <expression><![CDATA["logo.png"]]></expression>
                            </element>
                        </element>
                        """));
    }

    @Test
    void refusesImagesInsideFrames() {
        refuse(
                withElement(
                        """
                        <element kind="frame" x="0" y="0" width="100" height="20">
                            <element kind="image" x="0" y="0" width="10" height="10">
                                <expression><![CDATA["logo.png"]]></expression>
                            </element>
                        </element>
                        """));
    }

    @ParameterizedTest
    @ValueSource(strings = {"html", "rtf"})
    void refusesHtmlAndRtfMarkup(String markup) {
        refuse(
                template("", "$F{titulo}")
                        .replace(
                                "<element kind=\"textField\"",
                                "<element kind=\"textField\" markup=\"" + markup + "\""));
    }

    @Test
    void checksPropertyExpressions() {
        String property = "<propertyExpression name=\"p\"><![CDATA[%s]]></propertyExpression>";

        accept(
                template("", "$F{titulo}")
                        .replace("<expression>", property.formatted("\"x\"") + "<expression>"));
        refuse(
                template("", "$F{titulo}")
                        .replace(
                                "<expression>",
                                property.formatted("Runtime.getRuntime()") + "<expression>"));
    }

    /** A report whose crosstab runs a sub-dataset with the given connection and cell content. */
    private static String crosstab(String connection, String cell) {
        return HEADER.formatted("")
                + """
                <dataset name="sub">
                    <query language="sql"><![CDATA[SELECT 'a' AS k, 1 AS n]]></query>
                    <field name="k" class="java.lang.String"/>
                    <field name="n" class="java.lang.Integer"/>
                </dataset>
                <summary height="50">
                    <element kind="crosstab" x="0" y="0" width="200" height="50">
                        <dataset>
                            <datasetRun subDataset="sub">
                                <connectionExpression><![CDATA[%s]]></connectionExpression>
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
                        <cell width="50" height="20">
                            <contents>%s</contents>
                        </cell>
                    </element>
                </summary>
            </jasperReport>
            """
                        .formatted(connection, cell);
    }

    private static final String TOTAL_CELL =
            """
            <element kind="textField" x="0" y="0" width="50" height="20">
                <expression><![CDATA[$V{total}]]></expression>
            </element>
            """;

    @Test
    void acceptsCrosstabsOnTheReportConnection() {
        accept(crosstab(" $P{REPORT_CONNECTION} ", TOTAL_CELL));
    }

    @Test
    void refusesOtherConnectionsAndImagesInCrosstabs() {
        refuse(crosstab("java.sql.DriverManager.getConnection(\"jdbc:x\")", TOTAL_CELL));
        refuse(
                crosstab(
                        "$P{REPORT_CONNECTION}",
                        """
                        <element kind="image" x="0" y="0" width="10" height="10">
                            <expression><![CDATA["logo.png"]]></expression>
                        </element>
                        """));
    }

    @Test
    void refusesTheReportConnectionElsewhere() {
        refuse(template("", "$P{REPORT_CONNECTION}"));

        assertThrows(
                ReportException.class,
                () -> validator.checkExpression("$P{REPORT_CONNECTION}", java.util.Set.of()));
    }

    @Test
    void refusesDoctypes() {
        String accepted = template("SELECT 1", "$F{titulo}");

        accept(accepted);
        // A harmless declaration in an otherwise accepted template: only the DOCTYPE rule refuses
        // it.
        refuse(accepted.replace("?>", "?><!DOCTYPE jasperReport>"));
    }

    @Test
    void theXmlParserRefusesDoctypes() throws ReportException {
        byte[] plain = "<jasperReport/>".getBytes(StandardCharsets.UTF_8);
        byte[] withDoctype =
                "<!DOCTYPE jasperReport><jasperReport/>".getBytes(StandardCharsets.UTF_8);

        assertEquals("jasperReport", SecureXml.parse(plain).getDocumentElement().getTagName());
        assertThrows(ReportException.class, () -> SecureXml.parse(withDoctype));
    }

    @Test
    void refusesOtherDocuments() {
        refuse("<html/>");
        refuse("not xml");
    }
}
