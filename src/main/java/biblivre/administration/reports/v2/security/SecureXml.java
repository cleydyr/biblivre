package biblivre.administration.reports.v2.security;

import biblivre.administration.reports.v2.exception.ReportException;
import java.io.ByteArrayInputStream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;

/** Parses untrusted XML with DOCTYPE declarations, external entities and XInclude turned off. */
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
}
