package biblivre.view.taglibs;

import jakarta.servlet.jsp.PageContext;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Builds URLs for the legacy UI's files under {@code /static}. */
public final class StaticAssetUrl {

    /**
     * Request attribute holding a token that changes with every build (see {@code
     * BuildIdentity#assetVersion()}). The URLs carry it so browsers and proxies drop the copies
     * they cached from an earlier deploy.
     */
    public static final String VERSION_ATTRIBUTE = "staticAssetVersion";

    private StaticAssetUrl() {}

    public static String of(PageContext pageContext, String directory, String fileName) {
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
