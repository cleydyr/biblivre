package biblivre.administration.reports.v2.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import biblivre.administration.reports.ReportClock;
import biblivre.core.configurations.ConfigurationBO;
import biblivre.core.utils.Constants;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import net.sf.jasperreports.engine.JRParameter;
import org.junit.jupiter.api.Test;

class ReportFillServiceTimeZoneTest {

    @Test
    void parametersForFill_setsReportTimeZoneFromConfiguration() {
        ConfigurationBO configurationBO = mock(ConfigurationBO.class);
        when(configurationBO.getString(Constants.CONFIG_TIMEZONE)).thenReturn("America/Sao_Paulo");
        ReportClock reportClock = new ReportClock();
        reportClock.setConfigurationBO(configurationBO);

        JRParameter title = mock(JRParameter.class);
        when(title.getName()).thenReturn("title");
        doReturn(String.class).when(title).getValueClass();

        ReportFillService reportFillService = new ReportFillService();
        reportFillService.setReportClock(reportClock);

        Map<String, Object> parameters =
                reportFillService.parametersForFill(Map.of("title", "Acervo"), List.of(title));

        assertEquals("Acervo", parameters.get("title"));
        assertEquals(
                TimeZone.getTimeZone("America/Sao_Paulo"),
                parameters.get(JRParameter.REPORT_TIME_ZONE));
    }
}
