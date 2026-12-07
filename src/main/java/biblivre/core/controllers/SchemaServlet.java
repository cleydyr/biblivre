/*******************************************************************************
 * Este arquivo é parte do Biblivre5.
 *
 * Biblivre5 é um software livre; você pode redistribuí-lo e/ou
 * modificá-lo dentro dos termos da Licença Pública Geral GNU como
 * publicada pela Fundação do Software Livre (FSF); na versão 3 da
 * Licença, ou (caso queira) qualquer versão posterior.
 *
 * Este programa é distribuído na esperança de que possa ser  útil,
 * mas SEM NENHUMA GARANTIA; nem mesmo a garantia implícita de
 * MERCANTIBILIDADE OU ADEQUAÇÃO PARA UM FIM PARTICULAR. Veja a
 * Licença Pública Geral GNU para maiores detalhes.
 *
 * Você deve ter recebido uma cópia da Licença Pública Geral GNU junto
 * com este programa, Se não, veja em <http://www.gnu.org/licenses/>.
 *
 * @author Alberto Wagner <alberto@biblivre.org.br>
 * @author Danniel Willian <danniel@biblivre.org.br>
 ******************************************************************************/
package biblivre.core.controllers;

import biblivre.administration.setup.State;
import biblivre.cataloging.TabFieldsBO;
import biblivre.circulation.user.UserFieldBO;
import biblivre.core.ExtendedRequest;
import biblivre.core.ExtendedResponse;
import biblivre.core.IFCacheableJavascript;
import biblivre.core.RequestParserHelper;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.auth.AuthorizationPoints;
import biblivre.core.configurations.ConfigurationBO;
import biblivre.core.file.DiskFile;
import biblivre.core.file.HttpFileSender;
import biblivre.core.schemas.SchemaBO;
import biblivre.core.translations.LanguageBO;
import biblivre.core.translations.TranslationBO;
import biblivre.core.utils.Constants;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.File;
import java.io.IOException;
import java.io.Serial;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;

@Slf4j
public class SchemaServlet extends HttpServlet {

    @Serial private static final long serialVersionUID = 1L;

    static final String ERROR_PAGE = "/WEB-INF/jsp/error_fatal.jsp";

    private JspController jspController;

    private DownloadController downloadController;

    private JsonController jsonController;

    private UserFieldBO userFieldBO;

    private TabFieldsBO tabFieldsBO;

    private LanguageBO languageBO;

    private TranslationBO translationBO;

    private ConfigurationBO configurationBO;

    private SchemaBO schemaBO;

    private RequestParserHelper requestParserHelper;

    @Value("${biblivre.logo.href:https://biblivre.org.br}")
    private String logoHref;

    @Value("${biblivre.logo.image.src:/static/images/logo_biblivre.png}")
    private String logoImageSrc;

    @Value("${biblivre.logo.image.alt:Biblivre}")
    private String logoImageAlt;

    @Value("${biblivre.footer.copyright.pre:Copyright ©}")
    private String footerPre;

    @Value("${biblivre.footer.copyright.href:https://biblivre.org.br}")
    private String footerHref;

    @Value("${biblivre.footer.copyright.text:Biblivre}")
    private String footerText;

    @Override
    protected void service(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        // An error dispatch still carries the failed request's method and its
        // controller/module/action parameters. Routing it would run that action again, so
        // it only ever renders the error page.
        if (SchemaFilter.isErrorDispatch(request)) {
            renderErrorPage(request, response);

            return;
        }

        // Detour to the MVC controllers, i.e., Spring's DispatcherServlet if the request path
        // starts with /api
        if (request.getServletPath().startsWith("/api")
                || request.getServletPath().startsWith("/spa")) {
            forwardToDispatcherServlet(request, response);

            return;
        }

        wireUpControllers(request, response);

        super.service(request, response);
    }

    private static void renderErrorPage(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        response.setContentType("text/html;charset=UTF-8");

        // This page reads no schema, configuration or translations, so it also renders when
        // the original library could not be determined.
        request.getRequestDispatcher(ERROR_PAGE).forward(request, response);
    }

    private void wireUpControllers(HttpServletRequest request, HttpServletResponse response) {
        jspController.setRequest((ExtendedRequest) request);
        jspController.setResponse((ExtendedResponse) response);

        downloadController.setRequest((ExtendedRequest) request);
        downloadController.setResponse((ExtendedResponse) response);

        jsonController.setRequest((ExtendedRequest) request);
        jsonController.setResponse((ExtendedResponse) response);
    }

    @Override
    protected void doHead(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        String path = request.getServletPath();
        boolean isStatic = path.contains("static/") || path.contains("extra/");

        if (isStatic) {
            this.processStaticRequest(request, response, true);
        } else {
            this.processDynamicRequest(request, response, true);
        }
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) {
        try {
            String path = request.getServletPath();

            boolean isStatic = path.contains("static/") || path.contains("extra/");

            if (isStatic) {
                this.processStaticRequest(request, response);
            } else {
                this.processDynamicRequest(request, response);
            }
        } catch (Exception e) {
            log.error(e.getMessage(), e);
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        this.processDynamicRequest(request, response);
    }

    protected void processDynamicRequest(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        this.processDynamicRequest(request, response, false);
    }

    protected void processDynamicRequest(
            HttpServletRequest request, HttpServletResponse response, boolean headerOnly)
            throws ServletException, IOException {
        // Error dispatches, the only ones SchemaFilter lets through without a schema, are
        // answered in service(). Anything else arriving here without a schema is a bug.
        // Refuse instead of reading configuration:
        // a null schema crashes the configuration cache, and substituting another schema
        // would show the wrong library.
        SchemaThreadLocal.requireSchema();

        ExtendedRequest xRequest = (ExtendedRequest) request;
        ExtendedResponse xResponse = (ExtendedResponse) response;

        String controller = xRequest.getController();
        String module = xRequest.getString("module");
        String action = xRequest.getString("action");

        AuthorizationPoints notLoggedAtps = AuthorizationPoints.getNotLoggedInstance();
        xRequest.setAttribute("notLoggedAtps", notLoggedAtps);

        // If there is an action but there isn't any controller or module, it's
        // a menu action
        if (StringUtils.isBlank(controller)
                && StringUtils.isBlank(module)
                && StringUtils.isNotBlank(action)) {
            xRequest.setAttribute("module", "menu");
            controller = "jsp";
        } else if (StringUtils.isBlank(controller)
                && (xRequest.getBoolean("force_setup")
                        || configurationBO.getBoolean(Constants.CONFIG_NEW_LIBRARY))) {
            xRequest.setAttribute("module", "menu");
            xRequest.setAttribute("action", "setup");
            controller = "jsp";
        }

        ServletContext servletContext = getServletContext();

        servletContext.getContextPath();

        request.setAttribute("logoHref", servletContextAwareStaticPath(logoHref));
        request.setAttribute("logoImageSrc", servletContextAwareStaticPath(logoImageSrc));
        request.setAttribute("logoImageAlt", logoImageAlt);
        request.setAttribute("footerHref", footerHref);
        request.setAttribute("footerText", footerText);
        request.setAttribute("footerPre", footerPre);

        switch (controller) {
            case "jsp" -> {
                jspController.setHeaderOnly(headerOnly);
                jspController.processRequest();
            }
            case "json" -> {
                jsonController.setHeaderOnly(headerOnly);
                jsonController.processRequest();
            }
            case "download" -> {
                downloadController.setHeaderOnly(headerOnly);
                downloadController.processRequest();
            }
            case "media", "DigitalMediaController" -> {
                xRequest.setAttribute("module", "digitalmedia");
                xRequest.setAttribute("action", "download");
                downloadController.setHeaderOnly(headerOnly);
                downloadController.processRequest();
            }
            case "log" -> {
                xResponse.setContentType("text/html;charset=UTF-8");
                xRequest.dispatch("/WEB-INF/jsp/log.jsp", xResponse);
            }
            default -> {
                xResponse.setContentType("text/html;charset=UTF-8");
                String page = "/WEB-INF/jsp/index.jsp";
                if (State.LOCKED.get()) {
                    page = "/WEB-INF/jsp/progress.jsp";
                }
                xRequest.dispatch(page, xResponse);
            }
        }
    }

    protected void processStaticRequest(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        this.processStaticRequest(request, response, false);
    }

    protected void processStaticRequest(
            HttpServletRequest request, HttpServletResponse response, boolean headerOnly)
            throws ServletException, IOException {
        final String path = request.getServletPath();
        final String realPath =
                path.substring(path.lastIndexOf(path.contains("static/") ? "/static" : "/extra"));

        if (realPath.endsWith(".i18n.js")
                || realPath.endsWith(".form.js")
                || realPath.endsWith(".user_fields.js")) {
            String filename = StringUtils.substringAfterLast(path, "/");
            String[] params = StringUtils.split(filename, ".");

            // <schema>.<language>[.<n>].i18n.js, <schema>.circulation[.<n>].user_fields.js and
            // <schema>.cataloging.<record type>[.<n>].form.js, as written by JavascriptCache.
            String schema = params[0];

            if (params.length < 4 || !isServableSchema(request, schema)) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);

                return;
            }

            IFCacheableJavascript javascript;

            if (realPath.endsWith(".i18n.js")) {
                javascript =
                        SchemaThreadLocal.withSchema(schema, () -> translationBO.get(params[1]));
            } else if (realPath.endsWith(".user_fields.js")) {
                javascript = SchemaThreadLocal.withSchema(schema, userFieldBO::getFields);
            } else {
                javascript =
                        SchemaThreadLocal.withSchema(
                                schema, () -> tabFieldsBO.getFormFields(params[2]));
            }

            File cacheFile = javascript.getCacheFile();

            if (cacheFile != null) {
                DiskFile diskFile = new DiskFile(cacheFile, "application/javascript;charset=UTF-8");

                HttpFileSender.send(diskFile, request, response, headerOnly);
            } else {
                response.getOutputStream().print(javascript.toJavascriptString());
            }
            return;
        }

        // Other static files
        ExtendedRequest wrapped =
                new ExtendedRequest(request, requestParserHelper, languageBO, translationBO) {

                    @Override
                    public String getServletPath() {
                        return realPath;
                    }
                };

        forwardToDispatcherServlet(wrapped, response);
    }

    /**
     * Whether a cached script may be built for the library named in its file name.
     *
     * <p>The script URLs carry no library segment, so without a bound host the request itself
     * resolves to the global schema and any loaded library may be served. On a bound host only that
     * library may be served. An unknown name would otherwise become the connection's {@code
     * search_path} and fail on the missing {@code translations} table.
     */
    private boolean isServableSchema(HttpServletRequest request, String schema) {
        if (schema.equals(SchemaThreadLocal.get())) {
            return true;
        }

        return StringUtils.isBlank(SchemaUtil.extractBoundSchema(request))
                && schemaBO.isLoaded(schema);
    }

    private void forwardToDispatcherServlet(
            HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        RequestDispatcher requestDispatcher =
                this.getServletContext().getNamedDispatcher("dispatcherServlet");

        if (requestDispatcher == null) {
            throw new ServletException("Named dispatcher 'dispatcherServlet' is not available");
        }

        requestDispatcher.forward(request, response);
    }

    private String servletContextAwareStaticPath(String path) {
        if (path.contains("://")) { // this contains a protocol, do nothing
            return path;
        }

        ServletContext servletContext = getServletContext();

        return servletContext.getContextPath() + path;
    }

    @Autowired
    public void setJspController(JspController jspController) {
        this.jspController = jspController;
    }

    @Autowired
    public void setDownloadController(DownloadController downloadController) {
        this.downloadController = downloadController;
    }

    @Autowired
    public void setJsonController(JsonController jsonController) {
        this.jsonController = jsonController;
    }

    @Autowired
    public void setUserFields(UserFieldBO userFieldBO) {
        this.userFieldBO = userFieldBO;
    }

    @Autowired
    public void setTabFieldsBO(TabFieldsBO tabFieldsBO) {
        this.tabFieldsBO = tabFieldsBO;
    }

    @Autowired
    public void setLanguageBO(LanguageBO languageBO) {
        this.languageBO = languageBO;
    }

    @Autowired
    public void setTranslationBO(TranslationBO translationBO) {
        this.translationBO = translationBO;
    }

    @Autowired
    public void setConfigurationBO(ConfigurationBO configurationBO) {
        this.configurationBO = configurationBO;
    }

    @Autowired
    public void setSchemaBO(SchemaBO schemaBO) {
        this.schemaBO = schemaBO;
    }

    @Autowired
    public void setRequestParserHelper(RequestParserHelper requestParserHelper) {
        this.requestParserHelper = requestParserHelper;
    }
}
