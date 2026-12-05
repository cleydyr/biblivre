package biblivre.administration.reports;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.sql.Date;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class LegacyReportDateTimesTest {

    private static final Instant INSTANT = Instant.parse("2026-12-06T02:30:00Z");

    @Test
    void formatsTheSameInstantInTheConfiguredZone() {
        LegacyReportDateTimes saoPaulo = new LegacyReportDateTimes(ZoneId.of("America/Sao_Paulo"));
        LegacyReportDateTimes utc = new LegacyReportDateTimes(ZoneId.of("UTC"));
        java.util.Date value = java.util.Date.from(INSTANT);

        assertEquals("05/12/2026 23:30", saoPaulo.formatDateTime(value, "dd/MM/yyyy HH:mm"));
        assertEquals("06/12/2026 02:30", utc.formatDateTime(value, "dd/MM/yyyy HH:mm"));
        assertEquals("05/12/2026", saoPaulo.formatDate(value));
        assertEquals("06/12/2026", utc.formatDate(value));
    }

    @Test
    void fileNameUsesTheConfiguredZone() {
        LegacyReportDateTimes saoPaulo = new LegacyReportDateTimes(ZoneId.of("America/Sao_Paulo"));

        assertEquals("5122330_0", saoPaulo.fileNameSuffix(java.util.Date.from(INSTANT)));
    }

    @Test
    void blankZoneMatchesTheServerTimeZone() {
        java.util.Date value = java.util.Date.from(INSTANT);
        String pattern = "dd/MM/yyyy HH:mm";

        assertEquals(
                new LegacyReportDateTimes(ZoneId.systemDefault()).formatDateTime(value, pattern),
                LegacyReportDateTimes.systemDefault().formatDateTime(value, pattern));
    }

    @Test
    void databaseCalendarDatesAreNotShifted() {
        Date created = Date.valueOf("2026-12-06");

        assertEquals(
                "06/12/2026",
                new LegacyReportDateTimes(ZoneId.of("Pacific/Kiritimati")).formatDate(created));
    }
}
