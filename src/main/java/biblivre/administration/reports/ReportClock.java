package biblivre.administration.reports;

import biblivre.core.configurations.ConfigurationBO;
import biblivre.core.enums.ReportTimeZone;
import biblivre.core.utils.Constants;
import java.text.SimpleDateFormat;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Date;
import java.util.TimeZone;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Clock used when a report prints "now".
 *
 * <p>The value comes from {@link Constants#CONFIG_TIMEZONE}. When that configuration is missing,
 * blank, or not a valid IANA id, reports use {@link ReportTimeZone#DEFAULT} ({@code
 * America/Sao_Paulo}) instead of the JVM zone. Query bounds that the reader typed stay on {@link
 * ZoneId#systemDefault()}, because those strings are also passed to {@code to_date}.
 */
@Component
@Slf4j
public class ReportClock {
    private ConfigurationBO configurationBO;

    public ZoneId zoneId() {
        String configured =
                configurationBO == null ? "" : configurationBO.getString(Constants.CONFIG_TIMEZONE);

        if (configured != null && !configured.isBlank() && !ReportTimeZone.isValid(configured)) {
            log.warn(
                    "Invalid report time zone '{}'; using {}",
                    configured,
                    ReportTimeZone.DEFAULT.getZoneId());
        }

        return ReportTimeZone.resolve(configured);
    }

    public TimeZone timeZone() {
        return TimeZone.getTimeZone(zoneId());
    }

    public ZonedDateTime now() {
        return ZonedDateTime.now(zoneId());
    }

    public String format(Date instant, String pattern) {
        SimpleDateFormat formatter = new SimpleDateFormat(pattern);
        formatter.setTimeZone(timeZone());
        return formatter.format(instant);
    }

    @Autowired
    public void setConfigurationBO(ConfigurationBO configurationBO) {
        this.configurationBO = configurationBO;
    }
}
