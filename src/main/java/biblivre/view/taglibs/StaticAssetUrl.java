package biblivre.view.taglibs;

import jakarta.servlet.ServletRequest;
import jakarta.servlet.jsp.PageContext;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.apache.commons.lang3.StringUtils;

/** Builds URLs for the legacy UI's files under {@code /static}. */
public final class StaticAssetUrl {

    /**
     * Request attribute holding a token that changes with every build (see {@code
     * BuildIdentity#assetVersion()}). The URLs carry it so browsers and proxies drop the copies
     * they cached from an earlier deploy.
     */
    public static final String VERSION_ATTRIBUTE = "staticAssetVersion";

    /**
     * Request attribute holding the address of the host that serves copies of {@code /static}, when
     * one is configured (see docs/deployment-static-cdn.md).
     */
    public static final String BASE_URL_ATTRIBUTE = "staticAssetBaseUrl";

    private StaticAssetUrl() {}

    /**
     * Address of this build's copy of {@code /static} on the external host, or {@code null} when
     * the files come from Biblivre itself. The version is part of the path because the copies are
     * cached for a year: a build without one has no external address.
     */
    public static String externalBase(ServletRequest request) {
        if (request.getAttribute(BASE_URL_ATTRIBUTE) instanceof String baseUrl
                && request.getAttribute(VERSION_ATTRIBUTE) instanceof String version
                && !baseUrl.isBlank()
                && !version.isBlank()) {
            return new StringBuilder(StringUtils.stripEnd(baseUrl.trim(), "/"))
                    .append('/')
                    .append(URLEncoder.encode(version, StandardCharsets.UTF_8))
                    .append("/static")
                    .toString();
        }

        return null;
    }

    /** Scripts Biblivre writes for each library (see {@code SchemaServlet}); no copy has them. */
    private static boolean isGenerated(String fileName) {
        return fileName.endsWith(".i18n.js")
                || fileName.endsWith(".form.js")
                || fileName.endsWith(".user_fields.js");
    }

    public static String of(PageContext pageContext, String directory, String fileName) {
        String externalBase = externalBase(pageContext.getRequest());

        if (externalBase != null && !isGenerated(fileName)) {
            return externalBase + "/" + directory + "/" + fileName;
        }

        String url =
                pageContext.getServletContext().getContextPath()
                        + "/static/"
                        + directory
                        + "/"
                        + fileName;

        if (pageContext.getRequest().getAttribute(VERSION_ATTRIBUTE) instanceof String version
                && !version.isBlank()) {
            url += "?v=" + URLEncoder.encode(version, StandardCharsets.UTF_8);
        }

        return url;
    }
}
