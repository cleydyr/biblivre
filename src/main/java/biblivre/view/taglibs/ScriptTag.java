package biblivre.view.taglibs;

import jakarta.servlet.jsp.JspWriter;
import jakarta.servlet.jsp.PageContext;
import jakarta.servlet.jsp.tagext.SimpleTagSupport;
import lombok.Setter;

@Setter
public class ScriptTag extends SimpleTagSupport {
    private String fileName = "";

    @Override
    public void doTag() {
        final JspWriter out = getJspContext().getOut();

        try {
            String url =
                    StaticAssetUrl.of((PageContext) getJspContext(), "scripts", this.fileName);

            // Without crossorigin the browser hides the details of errors thrown by scripts
            // from another host, and error monitoring would only see "Script error."
            String crossOrigin = url.startsWith("http") ? " crossorigin=\"anonymous\"" : "";

            out.print(
                    "<script type=\"text/javascript\""
                            + crossOrigin
                            + " src=\""
                            + url
                            + "\"></script>");

        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
