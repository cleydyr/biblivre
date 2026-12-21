package biblivre.administration.reports.v2.security;

import biblivre.administration.reports.v2.exception.ReportException;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import net.sf.jasperreports.crosstabs.JRCrosstab;
import net.sf.jasperreports.crosstabs.JRCrosstabColumnGroup;
import net.sf.jasperreports.crosstabs.JRCrosstabDataset;
import net.sf.jasperreports.crosstabs.JRCrosstabMeasure;
import net.sf.jasperreports.crosstabs.JRCrosstabParameter;
import net.sf.jasperreports.crosstabs.JRCrosstabRowGroup;
import net.sf.jasperreports.engine.DefaultJasperReportsContext;
import net.sf.jasperreports.engine.JRBreak;
import net.sf.jasperreports.engine.JRComponentElement;
import net.sf.jasperreports.engine.JRDataset;
import net.sf.jasperreports.engine.JRElementGroup;
import net.sf.jasperreports.engine.JREllipse;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JRExpression;
import net.sf.jasperreports.engine.JRExpressionChunk;
import net.sf.jasperreports.engine.JRExpressionCollector;
import net.sf.jasperreports.engine.JRField;
import net.sf.jasperreports.engine.JRFrame;
import net.sf.jasperreports.engine.JRGenericElement;
import net.sf.jasperreports.engine.JRImage;
import net.sf.jasperreports.engine.JRLine;
import net.sf.jasperreports.engine.JRParameter;
import net.sf.jasperreports.engine.JRQuery;
import net.sf.jasperreports.engine.JRQueryChunk;
import net.sf.jasperreports.engine.JRRectangle;
import net.sf.jasperreports.engine.JRStaticText;
import net.sf.jasperreports.engine.JRSubreport;
import net.sf.jasperreports.engine.JRTextField;
import net.sf.jasperreports.engine.JRVariable;
import net.sf.jasperreports.engine.JRVisitor;
import net.sf.jasperreports.engine.design.JRDesignDataset;
import net.sf.jasperreports.engine.design.JRDesignExpression;
import net.sf.jasperreports.engine.design.JRDesignQuery;
import net.sf.jasperreports.engine.design.JasperDesign;
import net.sf.jasperreports.engine.util.JRElementsVisitor;
import net.sf.jasperreports.engine.xml.JRXmlLoader;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Checks an uploaded JRXML template (JasperReports 7 format) before Jasper compiles or fills it.
 *
 * <p>JasperReports compiles every expression of a template into Java code that runs inside the
 * server, and runs its query on a database connection. A template is therefore a program. This
 * validator only lets through templates whose expressions are built from literals, operators,
 * {@code $P{}}/{@code $F{}}/{@code $V{}}/{@code $R{}} references and a short list of
 * side-effect-free methods, and whose queries are single {@code SELECT} statements. Elements that
 * load classes, files or URLs (scriptlets, imports, subreports, images, components, style
 * templates) are refused.
 *
 * <p>The rules are an allow-list: anything they do not recognize is refused. They run twice: on the
 * XML, so that nothing the loader might skip or reinterpret gets through, and on the {@link
 * JasperDesign} Jasper loads from it, which is the object that is then compiled.
 */
@Component
public class JrxmlTemplateValidator {

    /** Methods an expression may call. None of them has side effects or reaches other objects. */
    static final Set<String> ALLOWED_METHODS =
            Set.of(
                    "toString",
                    "equals",
                    "equalsIgnoreCase",
                    "compareTo",
                    "length",
                    "isEmpty",
                    "isBlank",
                    "trim",
                    "strip",
                    "toUpperCase",
                    "toLowerCase",
                    "substring",
                    "startsWith",
                    "endsWith",
                    "contains",
                    "indexOf",
                    "charAt",
                    "concat",
                    "intValue",
                    "longValue",
                    "floatValue",
                    "doubleValue",
                    "booleanValue");

    private static final Set<String> ALLOWED_LITERALS = Set.of("true", "false", "null");

    /** Elements that load classes, files or URLs, or that run code of their own. */
    private static final Set<String> FORBIDDEN_ELEMENTS = Set.of("scriptlet", "import", "template");

    /**
     * Report element kinds ({@code <element kind="...">}) a template may use. Images, subreports,
     * charts, components (tables, lists, barcodes, maps) and generic elements load files, URLs or
     * classes, or run code of their own, so they are left out.
     */
    static final Set<String> ALLOWED_ELEMENT_KINDS =
            Set.of(
                    "staticText",
                    "textField",
                    "line",
                    "rectangle",
                    "ellipse",
                    "frame",
                    "break",
                    "crosstab");

    /** Attributes that name a class, factory, bundle or file for Jasper to load. */
    private static final Set<String> FORBIDDEN_ATTRIBUTES =
            Set.of(
                    "scriptletClass",
                    "formatFactoryClass",
                    "incrementerFactoryClass",
                    "percentageCalculatorClass",
                    "customizerClass",
                    "factoryClass",
                    "factory",
                    "baseFactory",
                    "objectFactory",
                    "resourceBundle",
                    "pdfFontName");

    /** Attributes that hold the class of a parameter, field, variable or crosstab value. */
    private static final Set<String> VALUE_CLASS_ATTRIBUTES =
            Set.of("class", "valueClass", "nestedType");

    /**
     * Classes a parameter, field, variable or crosstab value may have. The compiled report casts to
     * them, which loads them, and expressions call methods on them.
     */
    static final Set<String> ALLOWED_VALUE_CLASSES =
            Set.of(
                    "java.lang.Object",
                    "java.lang.String",
                    "java.lang.Boolean",
                    "java.lang.Character",
                    "java.lang.Byte",
                    "java.lang.Short",
                    "java.lang.Integer",
                    "java.lang.Long",
                    "java.lang.Float",
                    "java.lang.Double",
                    "java.lang.Number",
                    "java.math.BigDecimal",
                    "java.math.BigInteger",
                    "java.util.Date",
                    "java.util.UUID",
                    "java.sql.Date",
                    "java.sql.Time",
                    "java.sql.Timestamp",
                    "java.time.Instant",
                    "java.time.LocalDate",
                    "java.time.LocalTime",
                    "java.time.LocalDateTime",
                    "java.time.OffsetDateTime",
                    "java.time.OffsetTime",
                    "java.time.ZonedDateTime");

    /** Text markup a text element may use. HTML and RTF go through Swing's parsers. */
    private static final Set<String> ALLOWED_MARKUP = Set.of("", "none", "styled");

    /**
     * Report properties that would change how the query runs (timeouts, executers) or make the PDF
     * exporter read files (ICC profiles, fonts) or add scripts.
     */
    private static final Set<String> FORBIDDEN_PROPERTY_PREFIXES =
            Set.of(
                    "net.sf.jasperreports.jdbc.",
                    "net.sf.jasperreports.query.executer.",
                    "net.sf.jasperreports.export.pdf.",
                    "net.sf.jasperreports.export.pdfa.");

    /** Namespace of the JasperReports 6 (and earlier) JRXML format, which 7 no longer reads. */
    static final String LEGACY_NAMESPACE = "http://jasperreports.sourceforge.net/jasperreports";

    private static final String REPORT_CONNECTION_EXPRESSION = "$P{REPORT_CONNECTION}";

    /** Stands for a $P{}/$F{}/$V{}/$R{} reference while the Java text around it is scanned. */
    private static final char REFERENCE = '\u0001';

    private static final Set<String> SYSTEM_PARAMETERS = systemParameterNames();

    /**
     * Validates a template and returns the design Jasper loaded from it. Compile that design, not
     * the bytes again, so that what runs is what was checked.
     */
    public JasperDesign validate(byte[] jrxml) throws ReportException {
        Document document = parse(jrxml);

        Element root = document.getDocumentElement();

        if (LEGACY_NAMESPACE.equals(root.getNamespaceURI())) {
            throw invalid(
                    "o arquivo está no formato do JasperReports 6 ou anterior. Abra-o no Jaspersoft"
                            + " Studio 7 (ou mais recente), salve-o e envie-o novamente.");
        }

        if (!"jasperReport".equals(localName(root)) || root.getNamespaceURI() != null) {
            throw invalid("o arquivo não é um modelo JRXML.");
        }

        checkLanguage(root.getAttribute("language"));

        Set<String> parameters = declaredParameters(document);

        checkElement(root, parameters);

        JasperDesign design = load(jrxml);

        checkDesign(design, parameters);

        return design;
    }

    private static void checkLanguage(String language) throws ReportException {
        if (language != null && !language.isEmpty() && !"java".equalsIgnoreCase(language)) {
            throw invalid("apenas a linguagem de expressões \"java\" é permitida.");
        }
    }

    private void checkElement(Element element, Set<String> parameters) throws ReportException {
        String name = localName(element);

        if (element.getNamespaceURI() != null) {
            throw invalid("o elemento <" + element.getNodeName() + "> não é permitido.");
        }

        if (FORBIDDEN_ELEMENTS.contains(name)) {
            throw invalid("o elemento <" + name + "> não é permitido.");
        }

        if ("element".equals(name)) {
            checkElementKind(element.getAttribute("kind"));
        }

        checkAttributes(element);

        if ("property".equals(name) || "propertyExpression".equals(name)) {
            checkPropertyName(element.getAttribute("name"));
        }

        if ("query".equals(name)) {
            checkQuery(element.getAttribute("language"), element.getTextContent(), parameters);
        } else if ("connectionExpression".equals(name)
                && REPORT_CONNECTION_EXPRESSION.equals(element.getTextContent().strip())) {
            // Hands the report's own (read-only) connection to a dataset run; nothing else.
        } else if (isExpression(name)) {
            checkExpression(element.getTextContent(), parameters);
        }

        NodeList children = element.getChildNodes();

        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element child) {
                checkElement(child, parameters);
            }
        }
    }

    private static void checkElementKind(String kind) throws ReportException {
        if (!ALLOWED_ELEMENT_KINDS.contains(kind)) {
            throw invalid(
                    "elementos do tipo \""
                            + kind
                            + "\" não são permitidos. Use apenas "
                            + String.join(", ", ALLOWED_ELEMENT_KINDS.stream().sorted().toList())
                            + ".");
        }
    }

    private static void checkAttributes(Element element) throws ReportException {
        NamedNodeMap attributes = element.getAttributes();

        for (int i = 0; i < attributes.getLength(); i++) {
            Node attribute = attributes.item(i);
            String attributeName = localName(attribute);
            String value = attribute.getNodeValue();

            if (attribute.getNamespaceURI() != null) {
                if (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(attribute.getNamespaceURI())) {
                    continue;
                }

                throw invalid("o atributo \"" + attribute.getNodeName() + "\" não é permitido.");
            }

            if (VALUE_CLASS_ATTRIBUTES.contains(attributeName)) {
                checkValueClass(value);
            } else if (FORBIDDEN_ATTRIBUTES.contains(attributeName)
                    || attributeName.endsWith("Class")
                    || attributeName.endsWith("Factory")) {
                throw invalid("o atributo \"" + attributeName + "\" não é permitido.");
            } else if ("markup".equals(attributeName) && !ALLOWED_MARKUP.contains(value)) {
                throw invalid("a marcação de texto \"" + value + "\" não é permitida.");
            }
        }
    }

    private static void checkValueClass(String className) throws ReportException {
        if (className != null && !ALLOWED_VALUE_CLASSES.contains(className)) {
            throw invalid(
                    "o tipo \""
                            + className
                            + "\" não é permitido. Use tipos simples, como java.lang.String,"
                            + " java.lang.Integer, java.math.BigDecimal ou java.util.Date.");
        }
    }

    private static void checkPropertyName(String propertyName) throws ReportException {
        for (String prefix : FORBIDDEN_PROPERTY_PREFIXES) {
            if (propertyName.startsWith(prefix)) {
                throw invalid("a propriedade \"" + propertyName + "\" não é permitida.");
            }
        }
    }

    private static boolean isExpression(String elementName) {
        return elementName.endsWith("Expression") || "expression".equals(elementName);
    }

    void checkExpression(String text, Set<String> parameters) throws ReportException {
        if (text == null) {
            return;
        }

        JRExpressionChunk[] chunks = new JRDesignExpression(text).getChunks();

        if (chunks == null) {
            return;
        }

        StringBuilder java = new StringBuilder();

        for (JRExpressionChunk chunk : chunks) {
            switch (chunk.getType()) {
                case JRExpressionChunk.TYPE_TEXT -> java.append(chunk.getText());
                case JRExpressionChunk.TYPE_PARAMETER -> {
                    checkParameterReference(chunk.getText(), parameters);
                    java.append(REFERENCE);
                }
                case JRExpressionChunk.TYPE_FIELD,
                        JRExpressionChunk.TYPE_VARIABLE,
                        JRExpressionChunk.TYPE_RESOURCE ->
                        java.append(REFERENCE);
                default -> throw invalid("expressão com referência não suportada: " + text);
            }
        }

        checkJavaExpression(java.toString(), text);
    }

    private static void checkParameterReference(String parameter, Set<String> parameters)
            throws ReportException {
        if (!parameters.contains(parameter)) {
            throw invalid(
                    "a expressão usa o parâmetro \""
                            + parameter
                            + "\", que não é um parâmetro declarado pelo modelo.");
        }
    }

    /**
     * Scans the Java text of an expression, with every reference replaced by {@link #REFERENCE}.
     * Outside string and character literals it allows only ASCII operators, brackets, numbers,
     * whitespace, the literals {@code true}/{@code false}/{@code null} and calls to {@link
     * #ALLOWED_METHODS}. Unicode escapes are refused everywhere, because javac decodes them before
     * it reads literals.
     */
    static void checkJavaExpression(String java, String original) throws ReportException {
        int length = java.length();
        char previous = 0; // last significant character outside literals

        int i = 0;

        while (i < length) {
            char c = java.charAt(i);

            if (c == REFERENCE) {
                previous = c;
                i++;
            } else if (c == '"') {
                if (java.startsWith("\"\"\"", i)) {
                    throw invalidExpression(original);
                }

                i = skipLiteral(java, i, '"', original);
                previous = '"';
            } else if (c == '\'') {
                i = skipLiteral(java, i, '\'', original);
                previous = '\'';
            } else if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                i++;
            } else if (isAsciiDigit(c)) {
                i = skipNumber(java, i);
                previous = '0';
            } else if (isIdentifierStart(c)) {
                int end = i;

                while (end < length && isIdentifierPart(java.charAt(end))) {
                    end++;
                }

                String identifier = java.substring(i, end);

                boolean literal = ALLOWED_LITERALS.contains(identifier) && previous != '.';
                boolean methodCall =
                        previous == '.'
                                && ALLOWED_METHODS.contains(identifier)
                                && nextSignificant(java, end) == '(';

                if (!literal && !methodCall) {
                    throw invalidExpression(original);
                }

                previous = 'a';
                i = end;
            } else if ("+-*/%=!<>&|^~?:,.()[]".indexOf(c) >= 0) {
                if (c == '/' && i + 1 < length && "/*".indexOf(java.charAt(i + 1)) >= 0) {
                    throw invalidExpression(original); // comments
                }

                if (c == '-' && i + 1 < length && java.charAt(i + 1) == '>') {
                    throw invalidExpression(original); // lambdas
                }

                if (c == ':' && i + 1 < length && java.charAt(i + 1) == ':') {
                    throw invalidExpression(original); // method references
                }

                previous = c;
                i++;
            } else {
                // ; { } @ # $ \ ` and any non-ASCII or control character
                throw invalidExpression(original);
            }
        }
    }

    private static int skipLiteral(String java, int start, char quote, String original)
            throws ReportException {
        int i = start + 1;

        while (i < java.length()) {
            char c = java.charAt(i);

            if (c == quote) {
                return i + 1;
            }

            if (c == '\n' || c == '\r' || c == REFERENCE) {
                throw invalidExpression(original);
            }

            if (c == '\\') {
                if (i + 1 >= java.length()
                        || "btnfrs\"'\\01234567".indexOf(java.charAt(i + 1)) < 0) {
                    throw invalidExpression(original); // includes \\u escapes
                }

                i += 2;
                continue;
            }

            if (Character.isISOControl(c)) {
                throw invalidExpression(original);
            }

            i++;
        }

        throw invalidExpression(original);
    }

    /**
     * Skips a numeric literal: decimal digits or {@code 0x} hex digits, an optional exponent and an
     * optional type suffix. A letter after it is scanned as an identifier, so it is checked.
     */
    private static int skipNumber(String java, int start) {
        int i = start;
        int length = java.length();

        if (java.charAt(i) == '0'
                && i + 1 < length
                && (java.charAt(i + 1) == 'x' || java.charAt(i + 1) == 'X')) {
            i += 2;

            while (i < length && (isHexDigit(java.charAt(i)) || java.charAt(i) == '_')) {
                i++;
            }
        } else {
            while (i < length && (isAsciiDigit(java.charAt(i)) || java.charAt(i) == '_')) {
                i++;
            }

            if (i + 1 < length
                    && (java.charAt(i) == 'e' || java.charAt(i) == 'E')
                    && isAsciiDigit(java.charAt(i + 1))) {
                i++;

                while (i < length && isAsciiDigit(java.charAt(i))) {
                    i++;
                }
            }
        }

        if (i < length && "lLfFdD".indexOf(java.charAt(i)) >= 0) {
            i++;
        }

        return i;
    }

    private static char nextSignificant(String java, int start) {
        for (int i = start; i < java.length(); i++) {
            char c = java.charAt(i);

            if (c != ' ' && c != '\t' && c != '\n' && c != '\r') {
                return c;
            }
        }

        return 0;
    }

    private static void checkQuery(String language, String text, Set<String> parameters)
            throws ReportException {
        if (language != null && !language.isEmpty() && !"sql".equalsIgnoreCase(language)) {
            throw invalid("apenas consultas SQL são permitidas.");
        }

        JRDesignQuery query = new JRDesignQuery();
        query.setText(text);

        JRQueryChunk[] chunks = query.getChunks();

        StringBuilder sql = new StringBuilder();

        if (chunks != null) {
            for (JRQueryChunk chunk : chunks) {
                switch (chunk.getType()) {
                    case JRQueryChunk.TYPE_TEXT -> sql.append(chunk.getText());
                    case JRQueryChunk.TYPE_PARAMETER -> {
                        checkParameterReference(chunk.getText(), parameters);
                        sql.append('?');
                    }
                    default ->
                            throw invalid(
                                    "a consulta usa $P!{} ou $X{}, que não são permitidos. Use"
                                            + " $P{} para passar parâmetros.");
                }
            }
        }

        checkSql(sql.toString());
    }

    /**
     * Requires a single {@code SELECT} (or {@code WITH ... SELECT}) statement. The fill also runs
     * in a read-only transaction; refusing {@code ;} keeps a second statement from ending it.
     */
    static void checkSql(String sql) throws ReportException {
        String statement = sql.strip();

        if (statement.endsWith(";")) {
            statement = statement.substring(0, statement.length() - 1).strip();
        }

        if (statement.isEmpty()) {
            return;
        }

        if (statement.indexOf(';') >= 0) {
            throw invalid("a consulta deve ter uma única instrução, sem \";\".");
        }

        int start = 0;

        while (start < statement.length()
                && (statement.charAt(start) == '('
                        || Character.isWhitespace(statement.charAt(start)))) {
            start++;
        }

        int end = start;

        while (end < statement.length() && Character.isLetter(statement.charAt(end))) {
            end++;
        }

        String keyword = statement.substring(start, end).toLowerCase(Locale.ROOT);

        if (!keyword.equals("select") && !keyword.equals("with")) {
            throw invalid("a consulta deve começar com SELECT ou WITH.");
        }
    }

    private static JasperDesign load(byte[] jrxml) throws ReportException {
        try {
            return new JRXmlLoader(DefaultJasperReportsContext.getInstance())
                    .loadXML(new ByteArrayInputStream(jrxml));
        } catch (JRException | RuntimeException e) {
            throw invalid(
                    "o arquivo não pôde ser lido como um modelo do JasperReports 7: "
                            + e.getMessage());
        }
    }

    /** Runs the rules on the loaded design, the object that gets compiled. */
    private void checkDesign(JasperDesign design, Set<String> parameters) throws ReportException {
        checkLanguage(design.getLanguage());

        if (design.getImports() != null && design.getImports().length > 0) {
            throw invalid("o elemento <import> não é permitido.");
        }

        if (design.getTemplates().length > 0) {
            throw invalid("o elemento <template> não é permitido.");
        }

        if (design.getFormatFactoryClass() != null) {
            throw invalid("o atributo \"formatFactoryClass\" não é permitido.");
        }

        checkPropertyNames(design.getPropertiesMap().getPropertyNames());

        List<JRDataset> datasets = new ArrayList<>();
        datasets.add(design.getMainDataset());
        datasets.addAll(design.getDatasetsList());

        for (JRDataset dataset : datasets) {
            checkDataset(dataset, parameters);
        }

        ElementChecker elements = new ElementChecker();
        JRElementsVisitor.visitReport(design, elements);

        if (elements.refused != null) {
            throw invalid("elementos do tipo \"" + elements.refused + "\" não são permitidos.");
        }

        // Expressions the template did not write: those of Jasper's built-in variables (such as
        // PAGE_NUMBER), and the report connection handed to a crosstab's dataset run.
        Set<JRExpression> trusted = Collections.newSetFromMap(new IdentityHashMap<>());

        for (JRDataset dataset : datasets) {
            for (JRVariable variable : nonNull(dataset.getVariables())) {
                if (variable.isSystemDefined()) {
                    trusted.add(variable.getExpression());
                    trusted.add(variable.getInitialValueExpression());
                }
            }
        }

        for (JRCrosstab crosstab : elements.crosstabs) {
            checkCrosstab(crosstab, trusted);
        }

        JRExpressionCollector collector =
                JRExpressionCollector.collector(DefaultJasperReportsContext.getInstance(), design);

        List<JRExpression> expressions = new ArrayList<>(collector.getExpressions());

        for (JRDataset dataset : datasets) {
            expressions.addAll(collector.getExpressions(dataset));
        }

        for (JRCrosstab crosstab : elements.crosstabs) {
            expressions.addAll(collector.getExpressions(crosstab));
        }

        for (JRExpression expression : expressions) {
            if (!trusted.contains(expression)) {
                checkExpression(expression.getText(), parameters);
            }
        }
    }

    private static void checkDataset(JRDataset dataset, Set<String> parameters)
            throws ReportException {
        if (dataset.getScriptletClass() != null) {
            throw invalid("o atributo \"scriptletClass\" não é permitido.");
        }

        if (dataset.getScriptlets() != null && dataset.getScriptlets().length > 0) {
            throw invalid("o elemento <scriptlet> não é permitido.");
        }

        if (dataset.getResourceBundle() != null) {
            throw invalid("o atributo \"resourceBundle\" não é permitido.");
        }

        checkPropertyNames(dataset.getPropertiesMap().getPropertyNames());

        JRQuery query = dataset.getQuery();

        if (query != null) {
            checkQuery(query.getLanguage(), query.getText(), parameters);
        }

        for (JRParameter parameter : nonNull(dataset.getParameters())) {
            if (!parameter.isSystemDefined()) {
                checkValueClass(parameter.getValueClassName());
                checkValueClass(parameter.getNestedTypeName());
            }
        }

        for (JRField field : nonNull(dataset.getFields())) {
            checkValueClass(field.getValueClassName());
        }

        for (JRVariable variable : nonNull(dataset.getVariables())) {
            if (variable.isSystemDefined()) {
                continue;
            }

            checkValueClass(variable.getValueClassName());

            if (variable.getIncrementerFactoryClassName() != null) {
                throw invalid("o atributo \"incrementerFactoryClass\" não é permitido.");
            }
        }
    }

    private static void checkCrosstab(JRCrosstab crosstab, Set<JRExpression> reportConnections)
            throws ReportException {
        for (JRCrosstabParameter parameter : nonNull(crosstab.getParameters())) {
            if (!parameter.isSystemDefined()) {
                checkValueClass(parameter.getValueClassName());
            }
        }

        for (JRCrosstabRowGroup group : nonNull(crosstab.getRowGroups())) {
            checkValueClass(group.getBucket().getValueClassName());
        }

        for (JRCrosstabColumnGroup group : nonNull(crosstab.getColumnGroups())) {
            checkValueClass(group.getBucket().getValueClassName());
        }

        for (JRCrosstabMeasure measure : nonNull(crosstab.getMeasures())) {
            checkValueClass(measure.getValueClassName());

            if (measure.getIncrementerFactoryClassName() != null
                    || measure.getPercentageCalculatorClassName() != null) {
                throw invalid("medidas de tabela cruzada não podem indicar classes.");
            }
        }

        JRCrosstabDataset dataset = crosstab.getDataset();

        if (dataset != null && dataset.getDatasetRun() != null) {
            JRExpression connection = dataset.getDatasetRun().getConnectionExpression();

            if (connection != null
                    && REPORT_CONNECTION_EXPRESSION.equals(connection.getText().strip())) {
                // Hands the report's own (read-only) connection to the dataset run.
                reportConnections.add(connection);
            }
        }
    }

    private static void checkPropertyNames(String[] names) throws ReportException {
        for (String name : nonNull(names)) {
            checkPropertyName(name);
        }
    }

    private static <T> List<T> nonNull(T[] array) {
        return array == null ? List.of() : List.of(array);
    }

    /** Collects the crosstabs of a report and refuses element kinds that are not allowed. */
    private static final class ElementChecker implements JRVisitor {
        private final List<JRCrosstab> crosstabs = new ArrayList<>();

        private String refused;

        private void refuse(String kind) {
            if (refused == null) {
                refused = kind;
            }
        }

        @Override
        public void visitBreak(JRBreak breakElement) {}

        @Override
        public void visitCrosstab(JRCrosstab crosstab) {
            crosstabs.add(crosstab);
        }

        @Override
        public void visitElementGroup(JRElementGroup elementGroup) {}

        @Override
        public void visitEllipse(JREllipse ellipse) {}

        @Override
        public void visitFrame(JRFrame frame) {}

        @Override
        public void visitImage(JRImage image) {
            refuse("image");
        }

        @Override
        public void visitLine(JRLine line) {}

        @Override
        public void visitRectangle(JRRectangle rectangle) {}

        @Override
        public void visitStaticText(JRStaticText staticText) {}

        @Override
        public void visitSubreport(JRSubreport subreport) {
            refuse("subreport");
        }

        @Override
        public void visitTextField(JRTextField textField) {}

        @Override
        public void visitComponentElement(JRComponentElement componentElement) {
            refuse("component");
        }

        @Override
        public void visitGenericElement(JRGenericElement element) {
            refuse("generic");
        }
    }

    private static Set<String> declaredParameters(Document document) throws ReportException {
        Set<String> names = new HashSet<>();

        NodeList all = document.getElementsByTagNameNS("*", "parameter");

        for (int i = 0; i < all.getLength(); i++) {
            Element parameter = (Element) all.item(i);
            String name = parameter.getAttribute("name");

            if (SYSTEM_PARAMETERS.contains(name)) {
                throw invalid("o parâmetro \"" + name + "\" é reservado pelo JasperReports.");
            }

            if (!name.isEmpty()) {
                names.add(name);
            }
        }

        return names;
    }

    private static Document parse(byte[] jrxml) throws ReportException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature(
                    "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");

            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(null);

            return builder.parse(new ByteArrayInputStream(jrxml));
        } catch (Exception e) {
            throw new ReportException(
                    "O arquivo enviado não é um XML válido (declarações DOCTYPE não são"
                            + " permitidas).",
                    e);
        }
    }

    private static Set<String> systemParameterNames() {
        Set<String> names = new HashSet<>();

        for (JRParameter parameter : new JRDesignDataset(true).getParametersList()) {
            if (parameter.isSystemDefined()) {
                names.add(parameter.getName());
            }
        }

        return Set.copyOf(names);
    }

    private static String localName(Node node) {
        return node.getLocalName() != null ? node.getLocalName() : node.getNodeName();
    }

    private static boolean isAsciiDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isHexDigit(char c) {
        return isAsciiDigit(c) || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }

    private static boolean isIdentifierStart(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_';
    }

    private static boolean isIdentifierPart(char c) {
        return isIdentifierStart(c) || isAsciiDigit(c);
    }

    private static ReportException invalidExpression(String expression) {
        return invalid(
                "a expressão \""
                        + abbreviate(expression)
                        + "\" não é permitida. Expressões podem usar apenas $P{}, $F{}, $V{},"
                        + " literais, operadores e os métodos "
                        + String.join(", ", ALLOWED_METHODS.stream().sorted().toList())
                        + ".");
    }

    private static String abbreviate(String text) {
        String trimmed = text.strip();

        return trimmed.length() > 120 ? trimmed.substring(0, 117) + "..." : trimmed;
    }

    private static ReportException invalid(String reason) {
        return new ReportException("Modelo de relatório recusado: " + reason);
    }
}
