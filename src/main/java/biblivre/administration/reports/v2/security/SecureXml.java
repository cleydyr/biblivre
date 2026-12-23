package biblivre.administration.reports.v2.security;

import biblivre.administration.reports.v2.exception.ReportException;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.stream.IntStream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Parses untrusted XML with DOCTYPE declarations, external entities and XInclude turned off, and
 * lets DOM node lists be used in for-each loops.
 */
public final class SecureXml {

    private SecureXml() {}

    public static Document parse(byte[] xml) throws ReportException {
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

            return builder.parse(new ByteArrayInputStream(xml));
        } catch (Exception e) {
            throw new ReportException(
                    "O arquivo enviado não é um XML válido (declarações DOCTYPE não são"
                            + " permitidas).",
                    e);
        }
    }

    /** The nodes of a DOM node list, in order. */
    public static List<Node> nodes(NodeList list) {
        return IntStream.range(0, list.getLength()).mapToObj(list::item).toList();
    }

    /** The nodes of a DOM attribute map, in order. */
    public static List<Node> nodes(NamedNodeMap map) {
        return IntStream.range(0, map.getLength()).mapToObj(map::item).toList();
    }
}
