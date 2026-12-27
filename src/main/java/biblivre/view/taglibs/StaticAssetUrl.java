package biblivre.view.taglibs;

import biblivre.core.utils.GeneratedScripts;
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

    /**
     * Attribute (with its leading space) that script tags add when the file comes from another
     * host.
     */
    private static final String CROSSORIGIN_ATTRIBUTE = " crossorigin=\"anonymous\"";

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

    /**
     * Whether the URL points to another host: {@code http://}, {@code https://} (any letter case)
     * or scheme-relative ({@code //host}). Biblivre's own URLs start with its context path.
     */
    public static boolean isExternal(String url) {
        return url.startsWith("//")
                || StringUtils.startsWithIgnoreCase(url, "http://")
                || StringUtils.startsWithIgnoreCase(url, "https://");
    }

    /**
     * The {@code <script>} element that loads {@code url}. Without {@code crossorigin} the browser
     * hides the details of errors thrown by scripts from another host, and error monitoring would
     * only see "Script error.", so external URLs get it.
     */
    public static String scriptElement(String url) {
        return new StringBuilder("<script type=\"text/javascript\"")
                .append(isExternal(url) ? CROSSORIGIN_ATTRIBUTE : "")
                .append(" src=\"")
                .append(url)
                .append("\"></script>")
                .toString();
    }

    /** The {@code <script>} element that loads {@code directory/fileName} from {@code /static}. */
    public static String scriptElement(PageContext pageContext, String directory, String fileName) {
        return scriptElement(of(pageContext, directory, fileName));
    }

    public static String of(PageContext pageContext, String directory, String fileName) {
        String externalBase = externalBase(pageContext.getRequest());

        if (externalBase != null && !GeneratedScripts.isGenerated(fileName)) {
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
