package biblivre.administration.reports;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import biblivre.core.configurations.ConfigurationBO;
import biblivre.core.utils.Constants;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Date;
import java.util.TimeZone;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ReportClockTest {

    private final TimeZone originalDefault = TimeZone.getDefault();

    @AfterEach
    void restoreDefaultZone() {
        TimeZone.setDefault(originalDefault);
    }

    @Test
    void format_printsBrasiliaTimeWhenTheServerIsUtc() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        ReportClock reportClock = reportClock("America/Sao_Paulo");

        Date instant = Date.from(Instant.parse("2026-06-15T02:30:00Z"));

        assertEquals("14/06/2026 23:30", reportClock.format(instant, "dd/MM/yyyy HH:mm"));
    }

    @Test
    void format_fallsBackToBrasiliaWhenTheConfigurationIsBlank() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        ReportClock reportClock = reportClock("");

        Date instant = Date.from(Instant.parse("2026-01-15T02:30:00Z"));

        assertEquals("14/01/2026 23:30", reportClock.format(instant, "dd/MM/yyyy HH:mm"));
    }

    @Test
    void now_usesTheConfiguredZone() {
        ReportClock reportClock = reportClock("America/Manaus");

        ZonedDateTime now = reportClock.now();

        assertEquals(ZoneId.of("America/Manaus"), now.getZone());
    }

    private static ReportClock reportClock(String configuredZone) {
        ConfigurationBO configurationBO = mock(ConfigurationBO.class);
        when(configurationBO.getString(Constants.CONFIG_TIMEZONE)).thenReturn(configuredZone);
        ReportClock reportClock = new ReportClock();
        reportClock.setConfigurationBO(configurationBO);
        return reportClock;
    }
}
