package biblivre.administration.reports;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import biblivre.administration.reports.dto.BaseReportDto;
import biblivre.core.configurations.ConfigurationBO;
import biblivre.core.translations.TranslationsMap;
import biblivre.core.utils.Constants;
import java.time.Instant;
import java.util.Date;
import java.util.TimeZone;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.openpdf.text.Document;

class BaseBiblivreReportTimeZoneTest {

    private final TimeZone originalDefault = TimeZone.getDefault();

    @AfterEach
    void restoreDefaultZone() {
        TimeZone.setDefault(originalDefault);
    }

    @Test
    void generationClockUsesConfiguredZoneAndQueryFormatterStaysOnTheServerZone() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));

        ConfigurationBO configurationBO = mock(ConfigurationBO.class);
        when(configurationBO.getString(Constants.CONFIG_TIMEZONE)).thenReturn("America/Sao_Paulo");
        ReportClock reportClock = new ReportClock();
        reportClock.setConfigurationBO(configurationBO);

        ProbeReport report = new ProbeReport();
        report.setReportClock(reportClock);
        TranslationsMap translations = mock(TranslationsMap.class);
        when(translations.getText("format.datetime")).thenReturn("dd/MM/yyyy HH:mm");
        report.setI18n(translations);
        report.prepareFormats();

        Date midnightOnTheServer = Date.from(Instant.parse("2026-06-15T00:00:00Z"));

        assertEquals("14/06/2026 21:00", report.printedClock(midnightOnTheServer));
        assertEquals("15/06/2026 00:00", report.queryClock(midnightOnTheServer));
    }

    private static final class ProbeReport extends BaseBiblivreReport {
        @Override
        protected BaseReportDto getReportData(ReportsDTO dto) {
            return null;
        }

        @Override
        protected void generateReportBody(Document document, BaseReportDto reportData) {}

        @Override
        public ReportType getReportType() {
            return ReportType.SUMMARY;
        }

        private String printedClock(Date instant) {
            return formatGenerationTimestamp(instant);
        }

        private String queryClock(Date instant) {
            return dateFormat.format(instant);
        }
    }
}
