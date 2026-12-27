package biblivre.view.taglibs;

import biblivre.core.configurations.ConfigurationBO;
import biblivre.core.translations.TranslationsMap;
import biblivre.core.utils.Constants;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.jsp.JspWriter;
import jakarta.servlet.jsp.PageContext;
import jakarta.servlet.jsp.tagext.SimpleTagSupport;
import lombok.Setter;

@Setter
public class CultureScriptTag extends SimpleTagSupport {
    @Override
    public void doTag() {
        final PageContext pageContext = (PageContext) getJspContext();

        final JspWriter out = pageContext.getOut();

        ServletRequest request = pageContext.getRequest();

        TranslationsMap map = (TranslationsMap) request.getAttribute("translationsMap");

        String languageCode = map.getText("language_code");

        ConfigurationBO configurationBO = (ConfigurationBO) request.getAttribute("configurations");

        try {
            String url =
                    StaticAssetUrl.of(
                            pageContext,
                            "scripts",
                            "cultures/globalize.culture." + languageCode + ".js");

            // Same rule as ScriptTag: without crossorigin, errors from another host are hidden
            String crossOrigin =
                    StaticAssetUrl.isExternal(url) ? StaticAssetUrl.CROSSORIGIN_ATTRIBUTE : "";

            out.print(
                    new StringBuilder("<script type=\"text/javascript\"")
                            .append(crossOrigin)
                            .append(" src=\"")
                            .append(url)
                            .append("\"></script>")
                            .toString());

            out.print(
                    "<script type=\"text/javascript\" >Globalize.culture('"
                            + languageCode
                            + "');</script>");

            out.print(
                    "<script type=\"text/javascript\" >Globalize.culture().numberFormat.currency.symbol = '"
                            + configurationBO.getString(Constants.CONFIG_CURRENCY)
                            + "';</script>");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
