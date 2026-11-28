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

import biblivre.core.SchemaThreadLocal;
import biblivre.core.configurations.ConfigurationBO;
import biblivre.core.configurations.FlagsProvider;
import biblivre.core.monitoring.ClientMonitoringService;
import biblivre.core.schemas.SchemaBO;
import biblivre.core.utils.Constants;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

public class SchemaFilter implements Filter {
    private SchemaBO schemaBO;
    private ConfigurationBO configurationBO;
    private FlagsProvider flagsProvider;
    private ClientMonitoringService clientMonitoringService;

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        String boundSchema = SchemaUtil.extractBoundSchema(request);
        String pathSchema = SchemaUtil.extractPathSchema(request);

        if (StringUtils.isNotBlank(boundSchema)
                && (schemaBO.isNotLoaded(boundSchema)
                        || SchemaUtil.isForbiddenPathForBoundSchema(boundSchema, pathSchema))) {
            ((HttpServletResponse) response).sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        String schema =
                StringUtils.isNotBlank(boundSchema)
                        ? boundSchema
                        : SchemaUtil.extractSchema(request);

        if (schemaBO.isNotLoaded(schema)) {
            schema =
                    configurationBO.isMultipleSchemasEnabled()
                            ? Constants.GLOBAL_SCHEMA
                            : Constants.SINGLE_SCHEMA;
        }

        SchemaThreadLocal.setSchema(schema);

        HttpServletRequest httpRequest = (HttpServletRequest) request;

        request.setAttribute(
                "schemas", SchemaUtil.visibleSchemas(boundSchema, schemaBO.getSchemas()));

        request.setAttribute("configurations", configurationBO);

        request.setAttribute("flagsProvider", flagsProvider);

        boolean clientMonitoringEnabled = clientMonitoringService.isEnabled();
        request.setAttribute("clientMonitoringEnabled", clientMonitoringEnabled);
        if (clientMonitoringEnabled) {
            request.setAttribute(
                    "monitoringConfigJson", clientMonitoringService.clientConfigJson(httpRequest));
        }

        request.setAttribute(
                "spaHref", SchemaUtil.buildSpaSearchHref(httpRequest.getContextPath(), schema));

        try {
            chain.doFilter(request, response);
        } finally {
            SchemaThreadLocal.remove();
        }
    }

    @Autowired
    public void setSchemaBO(SchemaBO schemaBO) {
        this.schemaBO = schemaBO;
    }

    @Autowired
    public void setConfigurationBO(ConfigurationBO configurationBO) {
        this.configurationBO = configurationBO;
    }

    @Autowired
    public void setFlagsProvider(FlagsProvider flagsProvider) {
        this.flagsProvider = flagsProvider;
    }

    @Autowired
    public void setClientMonitoringService(ClientMonitoringService clientMonitoringService) {
        this.clientMonitoringService = clientMonitoringService;
    }
}
