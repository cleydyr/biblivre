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
            out.print(
                    "<script type=\"text/javascript\" src=\""
                            + StaticAssetUrl.of(
                                    (PageContext) getJspContext(), "scripts", this.fileName)
                            + "\"></script>");

        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
