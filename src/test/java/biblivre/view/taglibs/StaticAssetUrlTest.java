package biblivre.view.taglibs;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
