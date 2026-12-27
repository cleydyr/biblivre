package biblivre.core.controllers;

import biblivre.core.monitoring.ClientMonitoringService;
import biblivre.core.utils.Constants;
import biblivre.core.utils.HtmlSafeJson;
import biblivre.view.taglibs.StaticAssetUrl;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SpaViewController {

    private final ClientMonitoringService clientMonitoringService;

    public SpaViewController(ClientMonitoringService clientMonitoringService) {
        this.clientMonitoringService = clientMonitoringService;
    }

    @GetMapping("/spa/**")
    public String spaPage(Model model, HttpServletRequest request) {
        String contextPath = request.getContextPath();
        model.addAttribute("language", request.getAttribute("language"));
        model.addAttribute("contextPath", contextPath);
        model.addAttribute("contextPathJson", jsonQuoteForHtml(contextPath));

        String externalBase = StaticAssetUrl.externalBase(request);
        model.addAttribute(
                "spaStaticBase",
                externalBase != null
                        ? externalBase + "/spa"
                        : SchemaUtil.buildSpaStaticBase(contextPath));

        String key = System.getenv(Constants.FLAGSMITH_ENVIRONMENT_KEY);
        if (key == null) {
            key = "";
        }
        model.addAttribute("flagsmithEnvironmentKeyJson", jsonQuoteForHtml(key));
        String apiUrl = System.getenv(Constants.FLAGSMITH_API_URL);
        if (apiUrl == null) {
            apiUrl = "";
        }
        model.addAttribute("flagsmithApiUrlJson", jsonQuoteForHtml(apiUrl));
        model.addAttribute(
                "monitoringConfigJson", clientMonitoringService.clientConfigJson(request));

        String viteDevServer = System.getenv(Constants.VITE_DEV_SERVER);
        if (StringUtils.isNotBlank(viteDevServer)) {
            model.addAttribute("viteDevServer", StringUtils.removeEnd(viteDevServer, "/"));
            return "spa-dev";
        }

        return "spa";
    }

    private static String jsonQuoteForHtml(String value) {
        return HtmlSafeJson.quote(value);
    }
}
