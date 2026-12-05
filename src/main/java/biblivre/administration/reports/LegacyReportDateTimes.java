package biblivre.administration.reports;

import biblivre.core.utils.DateUtils;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.time.Clock;
import java.time.ZoneId;
import java.util.Calendar;
import java.util.Date;
import java.util.TimeZone;

/**
 * Formats the dates and times printed on legacy PDF reports in {@link #zone()}.
 *
 * <p>A fresh {@link SimpleDateFormat} is created per call. Translation patterns are not always
 * valid {@link java.time.format.DateTimeFormatter} patterns (some locales still use tokens that
 * only {@link SimpleDateFormat} accepts), so the legacy formatter stays.
 */
public final class LegacyReportDateTimes {
    private final ZoneId zone;
    private final Clock clock;

    public LegacyReportDateTimes(ZoneId zone) {
        this(zone, Clock.systemUTC());
    }

    public LegacyReportDateTimes(ZoneId zone, Clock clock) {
        this.zone = zone == null ? ZoneId.systemDefault() : zone;
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    public static LegacyReportDateTimes systemDefault() {
        return new LegacyReportDateTimes(ZoneId.systemDefault());
    }

    public ZoneId zone() {
        return zone;
    }

    public Date now() {
        return Date.from(clock.instant());
    }

    public String formatDateTime(Date value, String pattern) {
        if (value == null) {
            return "";
        }

        DateFormat format = new SimpleDateFormat(pattern);
        format.setTimeZone(TimeZone.getTimeZone(zone));
        return format.format(value);
    }

    /** Calendar date of an instant, {@code dd/MM/yyyy}, in {@link #zone()}. */
    public String formatDate(Date value) {
        return DateUtils.formatDate(value, zone);
    }

    /**
     * The {@code day month hour minute _ second} suffix legacy reports have always used in file
     * names, taken from {@code generatedAt} in {@link #zone()}.
     */
    public String fileNameSuffix(Date generatedAt) {
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone(zone));
        calendar.setTime(generatedAt);
        int day = calendar.get(Calendar.DATE);
        int month = calendar.get(Calendar.MONTH) + 1;
        int hour = calendar.get(Calendar.HOUR_OF_DAY);
        int minute = calendar.get(Calendar.MINUTE);
        int second = calendar.get(Calendar.SECOND);
        return "" + day + month + hour + minute + "_" + second;
    }
}
