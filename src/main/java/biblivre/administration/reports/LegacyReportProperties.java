package biblivre.administration.reports;

import java.time.DateTimeException;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Time zone used when legacy PDF reports print a date and time.
 *
 * <p>Override with the environment variable {@code BIBLIVRE_LEGACY_REPORTS_TIMEZONE} (an IANA id
 * such as {@code America/Sao_Paulo}, or an offset such as {@code -03:00}). Blank keeps the JVM
 * default, which is the server time zone.
 *
 * <p>This zone applies to instants formatted in Java (the page header, the generation clock, and
 * stored timestamps). Dates a librarian picks as a report period stay the calendar dates that were
 * submitted, because those strings are also the database filters. Dates formatted inside SQL stay
 * the wall-clock values stored in the database.
 *
 * @param timezone IANA time zone id, or blank for the JVM default
 */
@ConfigurationProperties(prefix = "biblivre.legacy-reports")
public record LegacyReportProperties(@DefaultValue("") String timezone) {

    public LegacyReportProperties {
        timezone = timezone == null ? "" : timezone.trim();
        zoneId(timezone);
    }

    public ZoneId zoneId() {
        return zoneId(timezone);
    }

    private static ZoneId zoneId(String timezone) {
        if (timezone == null || timezone.isBlank()) {
            return ZoneId.systemDefault();
        }

        try {
            return ZoneId.of(timezone);
        } catch (DateTimeException e) {
            throw new IllegalArgumentException(
                    "Invalid biblivre.legacy-reports.timezone (expected an IANA time zone id such as"
                            + " America/Sao_Paulo): "
                            + timezone,
                    e);
        }
    }
}
