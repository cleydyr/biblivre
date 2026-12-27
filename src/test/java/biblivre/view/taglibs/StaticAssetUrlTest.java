package biblivre.view.taglibs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockPageContext;
import org.springframework.mock.web.MockServletContext;

class StaticAssetUrlTest {

    static MockPageContext pageContext(String version) {
        MockServletContext servletContext = new MockServletContext();
        servletContext.setContextPath("/Biblivre6");

        MockHttpServletRequest request = new MockHttpServletRequest(servletContext);
        if (version != null) {
            request.setAttribute(StaticAssetUrl.VERSION_ATTRIBUTE, version);
        }

        return new MockPageContext(servletContext, request, new MockHttpServletResponse());
    }

    @Test
    void appendsTheBuildVersionSoDeploysReplaceCachedCopies() {
        assertEquals(
                "/Biblivre6/static/scripts/jquery.extras.js?v=97a3f30",
                StaticAssetUrl.of(pageContext("97a3f30"), "scripts", "jquery.extras.js"));
    }

    @Test
    void leavesTheUrlPlainWhenTheBuildHasNoVersion() {
        assertEquals(
                "/Biblivre6/static/styles/biblivre.css",
                StaticAssetUrl.of(pageContext(null), "styles", "biblivre.css"));
    }

    @Test
    void usesTheExternalHostWithTheVersionInThePath() {
        assertEquals(
                "https://estaticos.example/97a3f30/static/scripts/jquery.js",
                StaticAssetUrl.of(
                        externalPageContext("https://estaticos.example/", "97a3f30"),
                        "scripts",
                        "jquery.js"));
    }

    @Test
    void scriptsGeneratedForALibraryStayOnBiblivre() {
        for (String fileName :
                List.of(
                        "bib.pt-BR.1.i18n.js",
                        "bib.cataloging.biblio.1.form.js",
                        "bib.circulation.1.user_fields.js")) {
            assertEquals(
                    "/Biblivre6/static/scripts/" + fileName + "?v=97a3f30",
                    StaticAssetUrl.of(
                            externalPageContext("https://estaticos.example", "97a3f30"),
                            "scripts",
                            fileName));
        }
    }

    @Test
    void ignoresTheExternalHostWhenTheBuildHasNoVersion() {
        assertEquals(
                "/Biblivre6/static/styles/biblivre.css",
                StaticAssetUrl.of(
                        externalPageContext("https://estaticos.example", null),
                        "styles",
                        "biblivre.css"));
    }

    private static MockPageContext externalPageContext(String baseUrl, String version) {
        MockPageContext pageContext = pageContext(version);
        pageContext.getRequest().setAttribute(StaticAssetUrl.BASE_URL_ATTRIBUTE, baseUrl);
        return pageContext;
    }

    @Test
    void isExternalRecognizesEveryFormOfAnotherHost() {
        assertTrue(StaticAssetUrl.isExternal("https://cdn.example/a.js"));
        assertTrue(StaticAssetUrl.isExternal("HTTPS://cdn.example/a.js"));
        assertTrue(StaticAssetUrl.isExternal("http://cdn.example/a.js"));
        assertTrue(StaticAssetUrl.isExternal("//cdn.example/a.js"));
        assertFalse(StaticAssetUrl.isExternal("/biblivre/static/scripts/a.js"));
        assertFalse(StaticAssetUrl.isExternal("/static/scripts/a.js"));
    }

    @Test
    void scriptElementAddsCrossoriginOnlyForAnotherHost() {
        assertEquals(
                "<script type=\"text/javascript\" crossorigin=\"anonymous\""
                        + " src=\"https://cdn.example/a.js\"></script>",
                StaticAssetUrl.scriptElement("https://cdn.example/a.js"));
        assertEquals(
                "<script type=\"text/javascript\" src=\"/static/scripts/a.js\"></script>",
                StaticAssetUrl.scriptElement("/static/scripts/a.js"));
    }
}
