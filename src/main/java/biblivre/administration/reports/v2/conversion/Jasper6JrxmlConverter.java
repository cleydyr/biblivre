package biblivre.administration.reports.v2.conversion;

import biblivre.administration.reports.v2.exception.ReportException;
import biblivre.administration.reports.v2.security.SecureXml;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;
import org.springframework.stereotype.Component;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Rewrites a JRXML template from the JasperReports 6 format into the JasperReports 7 format.
 *
 * <p>The conversion is a fixed, structural mapping: every element and attribute of the old format
 * that custom reports can use has one rule, and anything without a rule is refused rather than
 * dropped, so a converted template means what the original meant or is not converted at all. It
 * covers what {@code JrxmlTemplateValidator} accepts (text, lines, shapes, frames, breaks, element
 * groups and crosstabs, with styles, parameters, fields, variables, groups and sub-datasets).
 * Elements the validator refuses, such as images and subreports, are refused here too.
 *
 * <p>The output still goes through the validator: a mistake here can only make a report look
 * different or be refused, not get past the security rules.
 */
@Component
public class Jasper6JrxmlConverter {

    /** Namespace of the JasperReports 6 (and earlier) format. */
    public static final String JASPER6_NAMESPACE =
            "http://jasperreports.sourceforge.net/jasperreports";

    private static final String XSI_NAMESPACE = XMLConstants.W3C_XML_SCHEMA_INSTANCE_NS_URI;

    /** Report elements the converter rewrites, by their JasperReports 6 element name. */
    private static final Set<String> ELEMENT_KINDS =
            Set.of(
                    "staticText",
                    "textField",
                    "line",
                    "rectangle",
                    "ellipse",
                    "frame",
                    "break",
                    "elementGroup",
                    "crosstab");

    /** JasperReports 6 elements that custom reports may not use at all. */
    private static final Set<String> FORBIDDEN =
            Set.of(
                    "image",
                    "subreport",
                    "componentElement",
                    "genericElement",
                    "scriptlet",
                    "import",
                    "template",
                    "reportFont",
                    "returnValue");

    private static final List<String> SECTIONS =
            List.of(
                    "background",
                    "title",
                    "pageHeader",
                    "columnHeader",
                    "detail",
                    "columnFooter",
                    "pageFooter",
                    "lastPageFooter",
                    "summary",
                    "noData");

    /** Returns whether the template is in the JasperReports 6 format. */
    public boolean isJasper6(byte[] jrxml) throws ReportException {
        return JASPER6_NAMESPACE.equals(
                SecureXml.parse(jrxml).getDocumentElement().getNamespaceURI());
    }

    /**
     * Converts a JasperReports 6 template; returns any other document unchanged, for the validator
     * to judge.
     */
    public byte[] convertIfJasper6(byte[] jrxml) throws ReportException {
        Document source = SecureXml.parse(jrxml);
        Element root = source.getDocumentElement();

        if (!JASPER6_NAMESPACE.equals(root.getNamespaceURI())) {
            return jrxml;
        }

        return serialize(new Conversion().report(root));
    }

    /**
     * Writes the converted document. The {@code kind} attribute of an element comes first: Jasper
     * reads it to pick the element's class, and when it comes later the parser has to buffer the
     * element and loses its text.
     */
    private static byte[] serialize(Document document) throws ReportException {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            XMLStreamWriter writer =
                    XMLOutputFactory.newFactory().createXMLStreamWriter(output, "UTF-8");

            writer.writeStartDocument("UTF-8", "1.0");
            writer.writeCharacters("\n");
            write(writer, document.getDocumentElement(), 0);
            writer.writeCharacters("\n");
            writer.writeEndDocument();
            writer.close();

            return output.toByteArray();
        } catch (XMLStreamException e) {
            throw new ReportException("Não foi possível converter o modelo de relatório.", e);
        }
    }

    private static void write(XMLStreamWriter writer, Element element, int depth)
            throws XMLStreamException {
        List<Node> children = new ArrayList<>();
        boolean hasElements = false;
        NodeList nodes = element.getChildNodes();

        for (int i = 0; i < nodes.getLength(); i++) {
            children.add(nodes.item(i));
            hasElements |= nodes.item(i) instanceof Element;
        }

        if (children.isEmpty()) {
            writer.writeEmptyElement(element.getTagName());
        } else {
            writer.writeStartElement(element.getTagName());
        }

        if (element.hasAttribute("kind")) {
            writer.writeAttribute("kind", element.getAttribute("kind"));
        }

        NamedNodeMap attributes = element.getAttributes();

        for (int i = 0; i < attributes.getLength(); i++) {
            Node attribute = attributes.item(i);

            if (!"kind".equals(attribute.getNodeName())) {
                writer.writeAttribute(attribute.getNodeName(), attribute.getNodeValue());
            }
        }

        if (children.isEmpty()) {
            return;
        }

        for (Node child : children) {
            if (child instanceof Element childElement) {
                writer.writeCharacters("\n" + "\t".repeat(depth + 1));
                write(writer, childElement, depth + 1);
            } else if (child.getNodeType() == Node.CDATA_SECTION_NODE) {
                writeCData(writer, child.getNodeValue());
            } else {
                writer.writeCharacters(child.getNodeValue());
            }
        }

        if (hasElements) {
            writer.writeCharacters("\n" + "\t".repeat(depth));
        }

        writer.writeEndElement();
    }

    /** CDATA cannot contain {@code ]]>}: such text is split over two sections. */
    private static void writeCData(XMLStreamWriter writer, String text) throws XMLStreamException {
        int start = 0;
        int end;

        while ((end = text.indexOf("]]>", start)) >= 0) {
            writer.writeCData(text.substring(start, end + 2));
            start = end + 2;
        }

        writer.writeCData(text.substring(start));
    }

    /** One conversion: holds the output document and every source element read. */
    private static final class Conversion {
        private final Document out;

        private final List<Source> sources = new ArrayList<>();

        Conversion() throws ReportException {
            try {
                out = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument();
            } catch (Exception e) {
                throw new ReportException("Não foi possível converter o modelo de relatório.", e);
            }
        }

        Document report(Element in) throws ReportException {
            Source source = new Source(in);
            Element report = out.createElement("jasperReport");
            out.appendChild(report);

            source.copy(
                    report,
                    "name",
                    "pageWidth",
                    "pageHeight",
                    "whenNoDataType",
                    "columnWidth",
                    "columnSpacing",
                    "leftMargin",
                    "rightMargin",
                    "topMargin",
                    "bottomMargin",
                    "isTitleNewPage",
                    "isSummaryNewPage",
                    "isSummaryWithPageHeaderAndFooter",
                    "isFloatColumnFooter",
                    "isIgnorePagination",
                    "uuid",
                    // Refused by the validator, with its own message.
                    "scriptletClass",
                    "resourceBundle",
                    "formatFactoryClass");

            // Written out: JasperReports 6 filled in these defaults when loading.
            report.setAttribute("language", source.take("language", "java"));
            report.setAttribute("columnCount", source.take("columnCount", "1"));
            report.setAttribute("printOrder", source.take("printOrder", "Vertical"));
            report.setAttribute("columnDirection", source.take("columnDirection", "LTR"));
            report.setAttribute("orientation", source.take("orientation", "Portrait"));
            report.setAttribute(
                    "whenResourceMissingType", source.take("whenResourceMissingType", "Null"));

            String sectionType = source.take("sectionType");

            if (sectionType != null && !"Band".equals(sectionType)) {
                throw unsupported("relatórios divididos em partes (sectionType=\"Part\")");
            }

            for (Element child : source.children()) {
                String name = child.getLocalName();

                switch (name) {
                    case "property" -> report.appendChild(property(child));
                    case "propertyExpression" -> report.appendChild(propertyExpression(child));
                    case "style" -> report.appendChild(style(child, "style"));
                    case "subDataset" -> report.appendChild(dataset(child));
                    case "parameter" -> report.appendChild(parameter(child));
                    case "queryString" -> report.appendChild(query(child));
                    case "field" -> report.appendChild(field(child));
                    case "sortField" -> report.appendChild(sortField(child));
                    case "variable" -> report.appendChild(variable(child));
                    case "filterExpression" ->
                            report.appendChild(expression(child, "filterExpression"));
                    case "group" -> report.appendChild(group(child));
                    default -> {
                        if (SECTIONS.contains(name)) {
                            Element section = section(child);

                            if (section != null) {
                                report.appendChild(section);
                            }
                        } else {
                            throw refused(child);
                        }
                    }
                }
            }

            for (Source read : sources) {
                read.checkAttributes();
            }

            return out;
        }

        // ---------------------------------------------------------------- declarations

        private Element property(Element in) throws ReportException {
            Source source = new Source(in);
            Element property = out.createElement("property");
            source.copy(property, "name", "value");
            source.noChildren();
            return property;
        }

        private Element propertyExpression(Element in) throws ReportException {
            Source source = new Source(in);
            Element property = out.createElement("propertyExpression");
            source.copy(property, "name", "evaluationTime");
            property.appendChild(out.createCDATASection(source.text()));
            return property;
        }

        private Element dataset(Element in) throws ReportException {
            Source source = new Source(in);
            Element dataset = out.createElement("dataset");
            source.copy(dataset, "name", "uuid", "scriptletClass", "resourceBundle");
            dataset.setAttribute(
                    "whenResourceMissingType", source.take("whenResourceMissingType", "Null"));

            for (Element child : source.children()) {
                switch (child.getLocalName()) {
                    case "property" -> dataset.appendChild(property(child));
                    case "propertyExpression" -> dataset.appendChild(propertyExpression(child));
                    case "parameter" -> dataset.appendChild(parameter(child));
                    case "queryString" -> dataset.appendChild(query(child));
                    case "field" -> dataset.appendChild(field(child));
                    case "sortField" -> dataset.appendChild(sortField(child));
                    case "variable" -> dataset.appendChild(variable(child));
                    case "filterExpression" ->
                            dataset.appendChild(expression(child, "filterExpression"));
                    case "group" -> dataset.appendChild(group(child));
                    default -> throw refused(child);
                }
            }

            return dataset;
        }

        private Element parameter(Element in) throws ReportException {
            Source source = new Source(in);
            Element parameter = out.createElement("parameter");
            source.copy(parameter, "name", "isForPrompting", "evaluationTime", "nestedType");
            parameter.setAttribute("class", source.take("class", "java.lang.String"));

            for (Element child : source.children()) {
                switch (child.getLocalName()) {
                    case "property" -> parameter.appendChild(property(child));
                    case "parameterDescription" ->
                            parameter.appendChild(textElement(child, "description"));
                    case "defaultValueExpression" ->
                            parameter.appendChild(expression(child, "defaultValueExpression"));
                    default -> throw refused(child);
                }
            }

            return parameter;
        }

        private Element query(Element in) throws ReportException {
            Source source = new Source(in);
            Element query = out.createElement("query");
            query.setAttribute("language", source.take("language", "sql"));
            query.appendChild(out.createCDATASection(source.text()));
            return query;
        }

        private Element field(Element in) throws ReportException {
            Source source = new Source(in);
            Element field = out.createElement("field");
            source.copy(field, "name");
            field.setAttribute("class", source.take("class", "java.lang.String"));

            for (Element child : source.children()) {
                switch (child.getLocalName()) {
                    case "property" -> field.appendChild(property(child));
                    case "propertyExpression" -> field.appendChild(propertyExpression(child));
                    case "fieldDescription" -> field.appendChild(textElement(child, "description"));
                    default -> throw refused(child);
                }
            }

            return field;
        }

        private Element sortField(Element in) throws ReportException {
            Source source = new Source(in);
            Element sortField = out.createElement("sortField");
            source.copy(sortField, "name");
            sortField.setAttribute("order", source.take("order", "Ascending"));
            sortField.setAttribute("type", source.take("type", "Field"));
            source.noChildren();
            return sortField;
        }

        private Element variable(Element in) throws ReportException {
            Source source = new Source(in);
            Element variable = out.createElement("variable");
            source.copy(variable, "name");
            variable.setAttribute("resetType", source.take("resetType", "Report"));
            source.copy(variable, "resetGroup");
            variable.setAttribute("incrementType", source.take("incrementType", "None"));
            source.copy(variable, "incrementGroup");
            variable.setAttribute("calculation", source.take("calculation", "Nothing"));
            source.copy(variable, "incrementerFactoryClass");
            variable.setAttribute("class", source.take("class", "java.lang.String"));

            for (Element child : source.children()) {
                switch (child.getLocalName()) {
                    case "variableDescription" ->
                            variable.appendChild(textElement(child, "description"));
                    case "variableExpression" ->
                            variable.appendChild(expression(child, "expression"));
                    case "initialValueExpression" ->
                            variable.appendChild(expression(child, "initialValueExpression"));
                    default -> throw refused(child);
                }
            }

            return variable;
        }

        private Element group(Element in) throws ReportException {
            Source source = new Source(in);
            Element group = out.createElement("group");
            source.copy(
                    group,
                    "name",
                    "isStartNewColumn",
                    "isStartNewPage",
                    "isResetPageNumber",
                    "isReprintHeaderOnEachPage",
                    "isReprintHeaderOnEachColumn",
                    "minHeightToStartNewPage",
                    "minDetailsToStartFromTop",
                    "keepTogether",
                    "preventOrphanFooter");

            group.setAttribute("footerPosition", source.take("footerPosition", "Normal"));

            for (Element child : source.children()) {
                switch (child.getLocalName()) {
                    case "groupExpression" -> group.appendChild(expression(child, "expression"));
                    case "groupHeader", "groupFooter" -> group.appendChild(bandList(child));
                    default -> throw refused(child);
                }
            }

            return group;
        }

        // ---------------------------------------------------------------- styles

        /**
         * Converts a style. JasperReports 6 also reads the attributes it deprecated (pen, border,
         * hAlign, lineSpacing, isStyledText); they become the elements and attributes that replaced
         * them, and the newer form wins when a template has both.
         */
        private Element style(Element in, String outName) throws ReportException {
            Source source = new Source(in);
            Element style = out.createElement(outName);
            source.copy(
                    style,
                    "name",
                    "isDefault",
                    "style",
                    "mode",
                    "forecolor",
                    "backcolor",
                    "fill",
                    "radius",
                    "scaleImage");
            alignments(source, style, true);
            source.copy(style, "rotation", "markup", "pattern", "isBlankWhenNull");
            styledText(source, style);
            font(source, style, "fontName", "fontSize");

            Pens pens = new Pens();
            pens.deprecatedBorders(source);
            Map<String, String> pen = Pens.deprecatedPen(source.take("pen"));
            Map<String, String> paragraph = deprecatedLineSpacing(source.take("lineSpacing"));
            Map<String, String> padding = new LinkedHashMap<>();

            for (String side :
                    List.of(
                            "padding",
                            "topPadding",
                            "leftPadding",
                            "bottomPadding",
                            "rightPadding")) {
                String value = source.take(side);

                if (value != null) {
                    padding.put(side, value);
                }
            }

            Element penElement = null;
            Element boxElement = null;
            Element paragraphElement = null;
            List<Element> conditionalStyles = new ArrayList<>();

            for (Element child : source.children()) {
                switch (child.getLocalName()) {
                    case "pen" -> penElement = child;
                    case "box" -> boxElement = child;
                    case "paragraph" -> paragraphElement = child;
                    case "conditionalStyle" -> conditionalStyles.add(child);
                    default -> throw refused(child);
                }
            }

            Element convertedPen = pen(penElement, "pen", pen);

            if (convertedPen != null) {
                style.appendChild(convertedPen);
            }

            Element box = box(boxElement, pens, padding);

            if (box != null) {
                style.appendChild(box);
            }

            Element convertedParagraph = paragraph(paragraphElement, paragraph);

            if (convertedParagraph != null) {
                style.appendChild(convertedParagraph);
            }

            for (Element conditionalStyle : conditionalStyles) {
                style.appendChild(conditionalStyle(conditionalStyle));
            }

            return style;
        }

        private Element conditionalStyle(Element in) throws ReportException {
            Source source = new Source(in);
            Element condition = null;
            Element style = null;

            for (Element child : source.children()) {
                switch (child.getLocalName()) {
                    case "conditionExpression" -> condition = child;
                    case "style" -> style = child;
                    default -> throw refused(child);
                }
            }

            if (style == null) {
                throw unsupported("estilos condicionais sem <style>");
            }

            Element conditional = style(style, "conditionalStyle");

            if (condition != null) {
                conditional.insertBefore(
                        expression(condition, "conditionExpression"), conditional.getFirstChild());
            }

            return conditional;
        }

        /**
         * Horizontal and vertical alignment. In styles the deprecated {@code hAlign}/{@code vAlign}
         * set both the text and the image alignment.
         */
        private void alignments(Source source, Element target, boolean images)
                throws ReportException {
            String hAlign = source.take("hAlign");
            String vAlign = source.take("vAlign");
            String hTextAlign = source.take("hTextAlign");
            String vTextAlign = source.take("vTextAlign");
            String hImageAlign = images ? source.take("hImageAlign") : null;
            String vImageAlign = images ? source.take("vImageAlign") : null;

            set(target, "hTextAlign", hTextAlign != null ? hTextAlign : hAlign);
            set(target, "vTextAlign", vTextAlign != null ? vTextAlign : vAlign);

            if (images) {
                set(
                        target,
                        "hImageAlign",
                        hImageAlign != null
                                ? hImageAlign
                                : "Justified".equals(hAlign) ? null : hAlign);
                set(target, "vImageAlign", vImageAlign != null ? vImageAlign : vAlign);
            }
        }

        /**
         * {@code isStyledText} was replaced by {@code markup}. JasperReports 6 applies it after
         * {@code markup}, so it wins when a template has both.
         */
        private void styledText(Source source, Element target) {
            String styledText = source.take("isStyledText");

            if (styledText != null) {
                target.setAttribute("markup", Boolean.parseBoolean(styledText) ? "styled" : "none");
            }
        }

        private void font(
                Source source, Element target, String fontNameAttribute, String sizeAttribute)
                throws ReportException {
            if (source.has("reportFont")) {
                throw refusedAttribute("reportFont");
            }

            set(target, "fontName", source.take(fontNameAttribute));
            set(target, "fontSize", source.take(sizeAttribute));
            source.copy(
                    target,
                    "isBold",
                    "isItalic",
                    "isUnderline",
                    "isStrikeThrough",
                    "pdfFontName",
                    "pdfEncoding",
                    "isPdfEmbedded");
        }

        private static Map<String, String> deprecatedLineSpacing(String lineSpacing) {
            Map<String, String> paragraph = new LinkedHashMap<>();

            if (lineSpacing != null) {
                paragraph.put("lineSpacing", lineSpacing);
            }

            return paragraph;
        }

        // ---------------------------------------------------------------- pens, boxes, paragraphs

        /**
         * A pen element. {@code defaults} come from deprecated attributes; the element's own
         * attributes win over them.
         */
        private Element pen(Element in, String outName, Map<String, String> defaults)
                throws ReportException {
            Map<String, String> attributes = new LinkedHashMap<>(defaults);

            if (in != null) {
                Source source = new Source(in);

                for (String name : List.of("lineWidth", "lineStyle", "lineColor")) {
                    String value = source.take(name);

                    if (value != null) {
                        attributes.put(name, value);
                    }
                }

                source.noChildren();
            } else if (attributes.isEmpty()) {
                return null;
            }

            Element pen = out.createElement(outName);
            attributes.forEach(pen::setAttribute);
            return pen;
        }

        private Element box(Element in, Pens pens, Map<String, String> padding)
                throws ReportException {
            Map<String, Element> sides = new LinkedHashMap<>();
            Map<String, String> attributes = new LinkedHashMap<>(padding);

            if (in != null) {
                Source source = new Source(in);
                pens.deprecatedBorders(source);

                for (String name :
                        List.of(
                                "padding",
                                "topPadding",
                                "leftPadding",
                                "bottomPadding",
                                "rightPadding")) {
                    String value = source.take(name);

                    if (value != null) {
                        attributes.put(name, value);
                    }
                }

                for (Element child : source.children()) {
                    String name = child.getLocalName();

                    if (!Pens.SIDES.contains(name)) {
                        throw refused(child);
                    }

                    sides.put(name, child);
                }
            }

            if (in == null && attributes.isEmpty() && pens.isEmpty()) {
                return null;
            }

            Element box = out.createElement("box");
            attributes.forEach(box::setAttribute);

            for (String side : Pens.SIDES) {
                Element pen = pen(sides.get(side), side, pens.get(side));

                if (pen != null) {
                    box.appendChild(pen);
                }
            }

            return box;
        }

        private Element paragraph(Element in, Map<String, String> defaults) throws ReportException {
            if (in == null && defaults.isEmpty()) {
                return null;
            }

            Element paragraph = out.createElement("paragraph");
            defaults.forEach(paragraph::setAttribute);

            if (in != null) {
                Source source = new Source(in);
                source.copy(
                        paragraph,
                        "lineSpacing",
                        "lineSpacingSize",
                        "firstLineIndent",
                        "leftIndent",
                        "rightIndent",
                        "spacingBefore",
                        "spacingAfter",
                        "tabStopWidth");

                for (Element child : source.children()) {
                    if (!"tabStop".equals(child.getLocalName())) {
                        throw refused(child);
                    }

                    Source tab = new Source(child);
                    Element tabStop = out.createElement("tabStop");
                    tab.copy(tabStop, "position");
                    tabStop.setAttribute("alignment", tab.take("alignment", "Left"));
                    tab.noChildren();
                    paragraph.appendChild(tabStop);
                }
            }

            return paragraph;
        }

        // ---------------------------------------------------------------- bands and elements

        /** A page section: its band becomes the section element itself. */
        private Element section(Element in) throws ReportException {
            Source source = new Source(in);
            String name = in.getLocalName();

            if ("detail".equals(name)) {
                return bandList(in);
            }

            List<Element> bands = source.children();

            if (bands.isEmpty()) {
                return null;
            }

            if (bands.size() > 1 || !"band".equals(bands.get(0).getLocalName())) {
                throw refused(bands.get(bands.size() > 1 ? 1 : 0));
            }

            Element section = out.createElement(name);
            band(bands.get(0), section);
            return section;
        }

        /** The detail section and group headers and footers keep their {@code <band>} elements. */
        private Element bandList(Element in) throws ReportException {
            Source source = new Source(in);
            Element list = out.createElement(in.getLocalName());

            for (Element child : source.children()) {
                if (!"band".equals(child.getLocalName())) {
                    throw refused(child);
                }

                Element band = out.createElement("band");
                band(child, band);
                list.appendChild(band);
            }

            return list;
        }

        private void band(Element in, Element band) throws ReportException {
            Source source = new Source(in);
            source.copy(band, "height", "splitType");

            String splitAllowed = source.take("isSplitAllowed");

            if (splitAllowed != null && !band.hasAttribute("splitType")) {
                band.setAttribute(
                        "splitType", Boolean.parseBoolean(splitAllowed) ? "Stretch" : "Prevent");
            }

            List<Element> properties = new ArrayList<>();

            for (Element child : source.children()) {
                switch (child.getLocalName()) {
                    case "property" -> properties.add(property(child));
                    case "printWhenExpression" ->
                            band.appendChild(expression(child, "printWhenExpression"));
                    default -> band.appendChild(reportElement(child));
                }
            }

            properties.forEach(band::appendChild);
        }

        private Element reportElement(Element in) throws ReportException {
            String kind = in.getLocalName();

            if (!ELEMENT_KINDS.contains(kind)) {
                throw refused(in);
            }

            return switch (kind) {
                case "elementGroup" -> elementGroup(in);
                case "crosstab" -> crosstab(in);
                default -> simpleElement(in, kind);
            };
        }

        private Element elementGroup(Element in) throws ReportException {
            Source source = new Source(in);
            Element group = out.createElement("element");
            group.setAttribute("kind", "elementGroup");

            for (Element child : source.children()) {
                group.appendChild(reportElement(child));
            }

            return group;
        }

        /** Text, lines, shapes, frames and breaks: {@code <element kind="...">}. */
        private Element simpleElement(Element in, String kind) throws ReportException {
            Source source = new Source(in);
            Element element = out.createElement("element");
            element.setAttribute("kind", kind);

            List<Element> children = source.children();

            if (children.isEmpty() || !"reportElement".equals(children.get(0).getLocalName())) {
                throw unsupported("o elemento <" + kind + "> sem <reportElement>");
            }

            List<Element> head = commonAttributes(children.get(0), element);

            switch (kind) {
                case "textField" -> {
                    source.copy(element, "textAdjust");
                    element.setAttribute("evaluationTime", source.take("evaluationTime", "Now"));
                    source.copy(
                            element,
                            "evaluationGroup",
                            "pattern",
                            "isBlankWhenNull",
                            "bookmarkLevel");
                    source.copyAs(element, "hyperlinkType", "linkType");
                    source.copyAs(element, "hyperlinkTarget", "linkTarget");

                    String stretch = source.take("isStretchWithOverflow");

                    if (stretch != null
                            && Boolean.parseBoolean(stretch)
                            && !element.hasAttribute("textAdjust")) {
                        element.setAttribute("textAdjust", "StretchHeight");
                    }

                    if (!element.hasAttribute("textAdjust")) {
                        element.setAttribute("textAdjust", "CutText");
                    }
                }
                case "line" ->
                        element.setAttribute("direction", source.take("direction", "TopDown"));
                case "rectangle" -> source.copy(element, "radius");
                case "break" -> element.setAttribute("type", source.take("type", "Page"));
                default -> {}
            }

            String borderSplitType = "frame".equals(kind) ? source.take("borderSplitType") : null;

            head.forEach(element::appendChild);

            Element box = null;
            Element pen = null;
            Element paragraph = null;
            List<Element> body = new ArrayList<>();

            for (Element child : children.subList(1, children.size())) {
                String name = child.getLocalName();

                switch (kind + "/" + name) {
                    case "staticText/box", "textField/box", "frame/box" ->
                            box = box(child, new Pens(), Map.of());
                    case "staticText/textElement", "textField/textElement" ->
                            paragraph = textFormat(child, element);
                    case "line/graphicElement",
                            "rectangle/graphicElement",
                            "ellipse/graphicElement" ->
                            pen = graphicElement(child, element);
                    case "staticText/text" -> body.add(staticText(child));
                    case "textField/textFieldExpression" ->
                            body.add(expression(child, "expression"));
                    case "textField/patternExpression",
                            "textField/anchorNameExpression",
                            "textField/bookmarkLevelExpression",
                            "textField/hyperlinkReferenceExpression",
                            "textField/hyperlinkWhenExpression",
                            "textField/hyperlinkAnchorExpression",
                            "textField/hyperlinkPageExpression",
                            "textField/hyperlinkTooltipExpression" ->
                            body.add(expression(child, name));
                    case "textField/hyperlinkParameter" -> body.add(hyperlinkParameter(child));
                    default -> {
                        if ("frame".equals(kind)) {
                            body.add(reportElement(child));
                        } else {
                            throw refused(child);
                        }
                    }
                }
            }

            if (borderSplitType != null) {
                Element split = out.createElement("borderSplitType");
                split.setTextContent(borderSplitType);
                element.appendChild(split);
            }

            for (Element part : new Element[] {pen, box, paragraph}) {
                if (part != null) {
                    element.appendChild(part);
                }
            }

            body.forEach(element::appendChild);
            return element;
        }

        /**
         * Moves the attributes of {@code <reportElement>} onto the element and returns its child
         * elements (properties and the print-when expression).
         */
        private List<Element> commonAttributes(Element in, Element element) throws ReportException {
            Source source = new Source(in);
            source.copy(
                    element,
                    "uuid",
                    "key",
                    "style",
                    "isPrintRepeatedValues",
                    "mode",
                    "x",
                    "y",
                    "width",
                    "height",
                    "isRemoveLineWhenBlank",
                    "isPrintInFirstWholeBand",
                    "isPrintWhenDetailOverflows",
                    "printWhenGroupChanges",
                    "forecolor",
                    "backcolor");
            // Written out: JasperReports 6 filled in these defaults when loading.
            element.setAttribute("positionType", source.take("positionType", "FixRelativeToTop"));
            element.setAttribute(
                    "stretchType", stretchType(source.take("stretchType", "NoStretch")));

            List<Element> head = new ArrayList<>();

            for (Element child : source.children()) {
                switch (child.getLocalName()) {
                    case "property" -> head.add(property(child));
                    case "propertyExpression" -> head.add(propertyExpression(child));
                    case "printWhenExpression" ->
                            head.add(expression(child, "printWhenExpression"));
                    default -> throw refused(child);
                }
            }

            return head;
        }

        /** {@code RelativeTo...} stretch types were renamed in JasperReports 6.4. */
        private static String stretchType(String value) {
            if (value == null) {
                return null;
            }

            return switch (value) {
                case "RelativeToTallestObject" -> "ElementGroupHeight";
                case "RelativeToBandHeight" -> "ContainerHeight";
                default -> value;
            };
        }

        /**
         * {@code <textElement>} and its {@code <font>}: their attributes move onto the element;
         * returns the paragraph.
         */
        private Element textFormat(Element in, Element element) throws ReportException {
            Source source = new Source(in);
            source.copyAs(element, "textAlignment", "hTextAlign");
            source.copyAs(element, "verticalAlignment", "vTextAlign");
            source.copy(element, "rotation", "markup");
            styledText(source, element);

            Map<String, String> paragraphDefaults =
                    deprecatedLineSpacing(source.take("lineSpacing"));
            Element paragraph = null;

            for (Element child : source.children()) {
                switch (child.getLocalName()) {
                    case "font" -> {
                        Source font = new Source(child);
                        font(font, element, "fontName", "size");
                        font.noChildren();
                    }
                    case "paragraph" -> paragraph = child;
                    default -> throw refused(child);
                }
            }

            return paragraph(paragraph, paragraphDefaults);
        }

        /** {@code <graphicElement>}: fill moves onto the element; returns the pen. */
        private Element graphicElement(Element in, Element element) throws ReportException {
            Source source = new Source(in);
            source.copy(element, "fill");

            String stretchType = stretchType(source.take("stretchType"));

            if (stretchType != null) {
                element.setAttribute("stretchType", stretchType);
            }

            Map<String, String> deprecated = Pens.deprecatedPen(source.take("pen"));
            Element pen = null;

            for (Element child : source.children()) {
                if (!"pen".equals(child.getLocalName())) {
                    throw refused(child);
                }

                pen = child;
            }

            return pen(pen, "pen", deprecated);
        }

        private Element hyperlinkParameter(Element in) throws ReportException {
            Source source = new Source(in);
            Element parameter = out.createElement("hyperlinkParameter");
            source.copy(parameter, "name");

            for (Element child : source.children()) {
                if (!"hyperlinkParameterExpression".equals(child.getLocalName())) {
                    throw refused(child);
                }

                parameter.appendChild(expression(child, "expression"));
            }

            return parameter;
        }

        // ---------------------------------------------------------------- crosstabs

        private Element crosstab(Element in) throws ReportException {
            Source source = new Source(in);
            Element crosstab = out.createElement("element");
            crosstab.setAttribute("kind", "crosstab");

            List<Element> children = source.children();

            if (children.isEmpty() || !"reportElement".equals(children.get(0).getLocalName())) {
                throw unsupported("o elemento <crosstab> sem <reportElement>");
            }

            List<Element> head = commonAttributes(children.get(0), crosstab);
            source.copy(
                    crosstab,
                    "isRepeatColumnHeaders",
                    "isRepeatRowHeaders",
                    "ignoreWidth",
                    "horizontalPosition");
            crosstab.setAttribute("columnBreakOffset", source.take("columnBreakOffset", "10"));
            crosstab.setAttribute("runDirection", source.take("runDirection", "LTR"));
            head.forEach(crosstab::appendChild);

            for (Element child : children.subList(1, children.size())) {
                switch (child.getLocalName()) {
                    case "box" -> crosstab.appendChild(box(child, new Pens(), Map.of()));
                    case "crosstabParameter" -> crosstab.appendChild(crosstabParameter(child));
                    case "parametersMapExpression" ->
                            crosstab.appendChild(expression(child, "parametersMapExpression"));
                    case "crosstabDataset" -> crosstab.appendChild(crosstabDataset(child));
                    case "crosstabHeaderCell" ->
                            crosstab.appendChild(cell(single(child), "headerCell"));
                    case "rowGroup" -> crosstab.appendChild(crosstabGroup(child, true));
                    case "columnGroup" -> crosstab.appendChild(crosstabGroup(child, false));
                    case "measure" -> crosstab.appendChild(measure(child));
                    case "crosstabCell" -> crosstab.appendChild(crosstabCell(child));
                    case "whenNoDataCell" ->
                            crosstab.appendChild(cell(single(child), "whenNoDataCell"));
                    default -> throw refused(child);
                }
            }

            return crosstab;
        }

        private Element crosstabParameter(Element in) throws ReportException {
            Source source = new Source(in);
            Element parameter = out.createElement("parameter");
            source.copy(parameter, "name");
            parameter.setAttribute("class", source.take("class", "java.lang.String"));

            for (Element child : source.children()) {
                if (!"parameterValueExpression".equals(child.getLocalName())) {
                    throw refused(child);
                }

                parameter.appendChild(expression(child, "expression"));
            }

            return parameter;
        }

        private Element crosstabDataset(Element in) throws ReportException {
            Source source = new Source(in);
            Element dataset = out.createElement("dataset");
            String preSorted = source.take("isDataPreSorted");

            for (Element child : source.children()) {
                if (!"dataset".equals(child.getLocalName())) {
                    throw refused(child);
                }

                Source inner = new Source(child);
                dataset.setAttribute("resetType", inner.take("resetType", "Report"));
                inner.copy(dataset, "resetGroup");
                dataset.setAttribute("incrementType", inner.take("incrementType", "None"));
                inner.copy(dataset, "incrementGroup");

                for (Element grandchild : inner.children()) {
                    switch (grandchild.getLocalName()) {
                        case "incrementWhenExpression" ->
                                dataset.appendChild(
                                        expression(grandchild, "incrementWhenExpression"));
                        case "datasetRun" -> dataset.appendChild(datasetRun(grandchild));
                        default -> throw refused(grandchild);
                    }
                }
            }

            set(dataset, "dataPreSorted", preSorted);
            return dataset;
        }

        private Element datasetRun(Element in) throws ReportException {
            Source source = new Source(in);
            Element run = out.createElement("datasetRun");
            source.copy(run, "uuid", "subDataset");

            for (Element child : source.children()) {
                switch (child.getLocalName()) {
                    case "property" -> run.appendChild(property(child));
                    case "parametersMapExpression" ->
                            run.appendChild(expression(child, "parametersMapExpression"));
                    case "datasetParameter" -> {
                        Source parameterSource = new Source(child);
                        Element parameter = out.createElement("parameter");
                        parameterSource.copy(parameter, "name");

                        for (Element expression : parameterSource.children()) {
                            if (!"datasetParameterExpression".equals(expression.getLocalName())) {
                                throw refused(expression);
                            }

                            parameter.appendChild(expression(expression, "expression"));
                        }

                        run.appendChild(parameter);
                    }
                    case "connectionExpression" ->
                            run.appendChild(expression(child, "connectionExpression"));
                    case "dataSourceExpression" ->
                            run.appendChild(expression(child, "dataSourceExpression"));
                    default -> throw refused(child);
                }
            }

            return run;
        }

        private Element crosstabGroup(Element in, boolean row) throws ReportException {
            Source source = new Source(in);
            Element group = out.createElement(row ? "rowGroup" : "columnGroup");
            source.copy(group, "name", row ? "width" : "height", "mergeHeaderCells");
            group.setAttribute("totalPosition", source.take("totalPosition", "None"));
            group.setAttribute("position", source.take("headerPosition", row ? "Top" : "Left"));

            for (Element child : source.children()) {
                switch (child.getLocalName()) {
                    case "bucket" -> group.appendChild(bucket(child));
                    case "crosstabRowHeader", "crosstabColumnHeader" -> {
                        if (row != "crosstabRowHeader".equals(child.getLocalName())) {
                            throw refused(child);
                        }

                        group.appendChild(cell(single(child), "header"));
                    }
                    case "crosstabTotalRowHeader", "crosstabTotalColumnHeader" -> {
                        if (row != "crosstabTotalRowHeader".equals(child.getLocalName())) {
                            throw refused(child);
                        }

                        group.appendChild(cell(single(child), "totalHeader"));
                    }
                    case "crosstabHeader" -> {
                        if (row) {
                            throw refused(child);
                        }

                        group.appendChild(cell(single(child), "crosstabHeader"));
                    }
                    default -> throw refused(child);
                }
            }

            return group;
        }

        private Element bucket(Element in) throws ReportException {
            Source source = new Source(in);
            Element bucket = out.createElement("bucket");
            bucket.setAttribute("order", source.take("order", "Ascending"));
            bucket.setAttribute("class", source.take("class", "java.lang.String"));

            for (Element child : source.children()) {
                switch (child.getLocalName()) {
                    case "bucketExpression" -> bucket.appendChild(expression(child, "expression"));
                    case "orderByExpression", "comparatorExpression" ->
                            bucket.appendChild(expression(child, child.getLocalName()));
                    default -> throw refused(child);
                }
            }

            return bucket;
        }

        private Element measure(Element in) throws ReportException {
            Source source = new Source(in);
            Element measure = out.createElement("measure");
            source.copy(
                    measure,
                    "name",
                    "class",
                    "incrementerFactoryClass",
                    "percentageCalculatorClass");
            measure.setAttribute("calculation", source.take("calculation", "Nothing"));
            measure.setAttribute("percentageType", source.take("percentageOf", "None"));

            for (Element child : source.children()) {
                if (!"measureExpression".equals(child.getLocalName())) {
                    throw refused(child);
                }

                measure.appendChild(expression(child, "expression"));
            }

            return measure;
        }

        private Element crosstabCell(Element in) throws ReportException {
            Source source = new Source(in);
            Element cell = out.createElement("cell");
            source.copy(cell, "width", "height", "rowTotalGroup", "columnTotalGroup");

            for (Element child : source.children()) {
                if (!"cellContents".equals(child.getLocalName())) {
                    throw refused(child);
                }

                cell.appendChild(cell(child, "contents"));
            }

            return cell;
        }

        /** The single {@code <cellContents>} of a crosstab header or cell wrapper. */
        private Element single(Element in) throws ReportException {
            Source source = new Source(in);
            List<Element> children = source.children();

            if (children.size() != 1 || !"cellContents".equals(children.get(0).getLocalName())) {
                throw unsupported(
                        "a célula <" + in.getLocalName() + "> sem um único <cellContents>");
            }

            return children.get(0);
        }

        /** {@code <cellContents>}: its attributes and children move into the named element. */
        private Element cell(Element in, String outName) throws ReportException {
            Source source = new Source(in);
            Element cell = out.createElement(outName);
            source.copy(cell, "backcolor", "mode", "style");

            List<Element> properties = new ArrayList<>();

            for (Element child : source.children()) {
                switch (child.getLocalName()) {
                    case "property" -> properties.add(property(child));
                    case "box" -> cell.appendChild(box(child, new Pens(), Map.of()));
                    default -> cell.appendChild(reportElement(child));
                }
            }

            properties.forEach(cell::appendChild);
            return cell;
        }

        // ---------------------------------------------------------------- text content

        private Element expression(Element in, String outName) throws ReportException {
            Source source = new Source(in);

            // JasperReports 6 ignores the class of an expression; 7 no longer accepts it.
            source.take("class");

            Element expression = out.createElement(outName);
            expression.appendChild(out.createCDATASection(source.text()));
            return expression;
        }

        /** Static text keeps its whitespace: JasperReports 6 does not trim it. */
        private Element staticText(Element in) throws ReportException {
            Source source = new Source(in);
            Element text = out.createElement("text");
            text.appendChild(out.createCDATASection(source.rawText()));
            return text;
        }

        private Element textElement(Element in, String outName) throws ReportException {
            Source source = new Source(in);
            Element element = out.createElement(outName);
            element.appendChild(out.createCDATASection(source.text()));
            return element;
        }

        private static void set(Element target, String name, String value) {
            if (value != null) {
                target.setAttribute(name, value);
            }
        }

        /**
         * A JasperReports 6 element being converted. Records which attributes were read; once the
         * whole template is converted, an attribute nobody read is refused instead of silently
         * dropped.
         */
        private final class Source {
            private final Element element;
            private final Set<String> taken = new HashSet<>();

            Source(Element element) {
                this.element = element;
                sources.add(this);
            }

            boolean has(String name) {
                return element.hasAttribute(name);
            }

            String take(String name) {
                taken.add(name);
                return element.hasAttribute(name) ? element.getAttribute(name) : null;
            }

            String take(String name, String defaultValue) {
                String value = take(name);
                return value != null ? value : defaultValue;
            }

            /**
             * Copies attributes. {@code isFoo} attributes are written as {@code foo}, the name
             * JasperReports 7 uses for every boolean that used to start with {@code is}.
             */
            void copy(Element target, String... names) {
                for (String name : names) {
                    copyAs(target, name, booleanName(name));
                }
            }

            void copyAs(Element target, String name, String targetName) {
                String value = take(name);

                if (value != null) {
                    target.setAttribute(targetName, value);
                }
            }

            List<Element> children() throws ReportException {
                List<Element> children = new ArrayList<>();
                NodeList nodes = element.getChildNodes();

                for (int i = 0; i < nodes.getLength(); i++) {
                    Node node = nodes.item(i);

                    if (node instanceof Element child) {
                        if (!JASPER6_NAMESPACE.equals(child.getNamespaceURI())) {
                            throw refused(child);
                        }

                        String name = child.getLocalName();

                        if (FORBIDDEN.contains(name) || name.endsWith("Chart")) {
                            throw forbidden(name);
                        }

                        children.add(child);
                    } else if ((node.getNodeType() == Node.TEXT_NODE
                                    || node.getNodeType() == Node.CDATA_SECTION_NODE)
                            && !node.getNodeValue().isBlank()) {
                        throw unsupported("texto solto dentro de <" + element.getLocalName() + ">");
                    }
                }

                return children;
            }

            void noChildren() throws ReportException {
                List<Element> children = children();

                if (!children.isEmpty()) {
                    throw refused(children.get(0));
                }
            }

            /**
             * The text of an expression, query or description, trimmed as JasperReports 6 trims
             * element text when it loads a template.
             */
            String text() throws ReportException {
                NodeList nodes = element.getChildNodes();

                for (int i = 0; i < nodes.getLength(); i++) {
                    if (nodes.item(i) instanceof Element child) {
                        throw refused(child);
                    }
                }

                return element.getTextContent().strip();
            }

            String rawText() throws ReportException {
                String text = text();
                return element.getTextContent();
            }

            void checkAttributes() throws ReportException {
                NamedNodeMap attributes = element.getAttributes();

                for (int i = 0; i < attributes.getLength(); i++) {
                    Attr attribute = (Attr) attributes.item(i);
                    String namespace = attribute.getNamespaceURI();

                    if (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(namespace)
                            || XSI_NAMESPACE.equals(namespace)) {
                        continue;
                    }

                    if (namespace != null || !taken.contains(attribute.getLocalName())) {
                        throw refusedAttribute(attribute.getName());
                    }
                }
            }
        }
    }

    /** Pens of a box, built from the deprecated border attributes of JasperReports 6. */
    private static final class Pens {
        static final List<String> SIDES =
                List.of("pen", "topPen", "leftPen", "bottomPen", "rightPen");

        private final Map<String, Map<String, String>> pens = new LinkedHashMap<>();

        void deprecatedBorders(Conversion.Source source) {
            for (String side : SIDES) {
                String prefix = "pen".equals(side) ? "" : side.substring(0, side.length() - 3);
                String borderAttribute = prefix.isEmpty() ? "border" : prefix + "Border";
                String border = source.take(borderAttribute);
                String color = source.take(borderAttribute + "Color");

                Map<String, String> pen = new LinkedHashMap<>(deprecatedPen(border));

                if (color != null) {
                    pen.put("lineColor", color);
                }

                if (!pen.isEmpty()) {
                    pens.computeIfAbsent(side, s -> new LinkedHashMap<>()).putAll(pen);
                }
            }
        }

        Map<String, String> get(String side) {
            return pens.getOrDefault(side, Map.of());
        }

        boolean isEmpty() {
            return pens.isEmpty();
        }

        /** The pen a deprecated {@code pen}/{@code border} value stood for. */
        static Map<String, String> deprecatedPen(String value) {
            Map<String, String> pen = new LinkedHashMap<>();

            if (value == null) {
                return pen;
            }

            switch (value) {
                case "None" -> {
                    pen.put("lineWidth", "0.0");
                    pen.put("lineStyle", "Solid");
                }
                case "Thin" -> {
                    pen.put("lineWidth", "0.5");
                    pen.put("lineStyle", "Solid");
                }
                case "1Point" -> {
                    pen.put("lineWidth", "1.0");
                    pen.put("lineStyle", "Solid");
                }
                case "2Point" -> {
                    pen.put("lineWidth", "2.0");
                    pen.put("lineStyle", "Solid");
                }
                case "4Point" -> {
                    pen.put("lineWidth", "4.0");
                    pen.put("lineStyle", "Solid");
                }
                case "Dotted" -> {
                    pen.put("lineWidth", "1.0");
                    pen.put("lineStyle", "Dashed");
                }
                default -> pen.put("lineStyle", value); // refused by Jasper when loading
            }

            return pen;
        }
    }

    private static String booleanName(String name) {
        if (name.length() > 2 && name.startsWith("is") && Character.isUpperCase(name.charAt(2))) {
            return Character.toLowerCase(name.charAt(2)) + name.substring(3);
        }

        return name;
    }

    private static ReportException refused(Element element) {
        String name =
                element.getLocalName() != null ? element.getLocalName() : element.getNodeName();

        if (FORBIDDEN.contains(name) || name.endsWith("Chart")) {
            return forbidden(name);
        }

        return unsupported("o elemento <" + name + ">");
    }

    private static ReportException forbidden(String name) {
        return new ReportException(
                "Modelo de relatório recusado: o elemento <"
                        + name
                        + "> não é permitido em relatórios personalizados.");
    }

    private static ReportException refusedAttribute(String name) {
        return unsupported("o atributo \"" + name + "\"");
    }

    private static ReportException unsupported(String what) {
        return new ReportException(
                "Não foi possível converter automaticamente este modelo do JasperReports 6: "
                        + what
                        + " não é suportado na conversão. Abra-o no Jaspersoft Studio 7 (ou mais"
                        + " recente), salve-o e envie-o novamente.");
    }
}
