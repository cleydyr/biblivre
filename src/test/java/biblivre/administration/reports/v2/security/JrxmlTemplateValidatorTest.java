package biblivre.administration.reports.v2.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
            <jasperReport xmlns="http://jasperreports.sourceforge.net/jasperreports" name="r"\
             pageWidth="595" pageHeight="842" columnWidth="555" leftMargin="20" rightMargin="20"\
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
                <queryString><![CDATA[%s]]></queryString>
                <field name="titulo" class="java.lang.String"/>
                <detail>
                    <band height="20">
                        <textField>
                            <reportElement x="0" y="0" width="555" height="20"/>
                            <textFieldExpression><![CDATA[%s]]></textFieldExpression>
                        </textField>
                    </band>
                </detail>
            </jasperReport>
            """
                        .formatted(query, expression);
    }

    private void accept(String jrxml) {
        assertDoesNotThrow(() -> validator.validate(jrxml.getBytes(StandardCharsets.UTF_8)));
    }

    private void refuse(String jrxml) {
        assertThrows(
                ReportException.class,
                () -> validator.validate(jrxml.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void acceptsTheE2eFixture() throws Exception {
        Path fixture = Path.of("e2e/fixtures/simple-report.jrxml");

        assertDoesNotThrow(() -> validator.validate(Files.readAllBytes(fixture)));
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
                        .replace("<queryString>", "<queryString language=\"xpath\">"));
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
            })
    void refusesClassAttributes(String attribute) {
        refuse(template(attribute, "", "", "$F{titulo}"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "<import value=\"java.io.File\"/>",
                "<template><![CDATA[\"styles.jrtx\"]]></template>",
                "<scriptlet name=\"s\" class=\"com.example.Scriptlet\"/>",
                "<property name=\"net.sf.jasperreports.jdbc.query.timeout\" value=\"0\"/>",
                "<property name=\"net.sf.jasperreports.query.executer.factory.sql\""
                        + " value=\"com.example.Factory\"/>",
                "<parameter name=\"REPORT_CONNECTION\" class=\"java.sql.Connection\"/>",
                "<variable name=\"v\" class=\"java.lang.Integer\""
                        + " incrementerFactoryClass=\"com.example.Factory\"/>",
            })
    void refusesDangerousDeclarations(String declaration) {
        refuse(template("", declaration, "", "$F{titulo}"));
    }

    @Test
    void refusesSubreportsAndImages() {
        String band =
                """
                <subreport>
                    <reportElement x="0" y="0" width="10" height="10"/>
                    <subreportExpression><![CDATA["sub.jasper"]]></subreportExpression>
                </subreport>
                """;
        refuse(template("", "$F{titulo}").replace("<textField>", band + "<textField>"));

        String image =
                """
                <image>
                    <reportElement x="0" y="0" width="10" height="10"/>
                    <imageExpression><![CDATA["http://169.254.169.254/"]]></imageExpression>
                </image>
                """;
        refuse(template("", "$F{titulo}").replace("<textField>", image + "<textField>"));
    }

    @Test
    void acceptsTheReportConnectionForDatasetRuns() {
        assertDoesNotThrow(
                () ->
                        validator.checkExpression(
                                "connectionExpression",
                                " $P{REPORT_CONNECTION} ",
                                java.util.Set.of()));

        assertThrows(
                ReportException.class,
                () ->
                        validator.checkExpression(
                                "textFieldExpression",
                                "$P{REPORT_CONNECTION}",
                                java.util.Set.of()));
    }

    @Test
    void refusesDoctypes() {
        String xxe =
                """
                <?xml version="1.0"?>
                <!DOCTYPE jasperReport [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
                <jasperReport xmlns="http://jasperreports.sourceforge.net/jasperreports" name="&xxe;"/>
                """;

        refuse(xxe);
    }

    @Test
    void refusesOtherDocuments() {
        refuse("<html/>");
        refuse("not xml");
    }
}
