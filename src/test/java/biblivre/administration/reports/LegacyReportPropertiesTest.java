package biblivre.administration.reports;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.BindException;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.core.env.SystemEnvironmentPropertySource;

class LegacyReportPropertiesTest {

    static LegacyReportProperties bind(Map<String, String> properties) {
        return new Binder(new MapConfigurationPropertySource(properties))
                .bindOrCreate("biblivre.legacy-reports", LegacyReportProperties.class);
    }

    @Test
    void blankKeepsTheServerTimeZone() {
        assertEquals(ZoneId.systemDefault(), bind(Map.of()).zoneId());
        assertEquals(
                ZoneId.systemDefault(),
                bind(Map.of("biblivre.legacy-reports.timezone", "")).zoneId());
        assertEquals(
                ZoneId.systemDefault(),
                bind(Map.of("biblivre.legacy-reports.timezone", "   ")).zoneId());
    }

    @Test
    void bindsAnIanaTimeZone() {
        LegacyReportProperties properties =
                bind(Map.of("biblivre.legacy-reports.timezone", " America/Sao_Paulo "));

        assertEquals("America/Sao_Paulo", properties.timezone());
        assertEquals(ZoneId.of("America/Sao_Paulo"), properties.zoneId());
    }

    @Test
    void environmentVariableSetsTheTimeZone() {
        Map<String, Object> environment = new HashMap<>();
        environment.put("BIBLIVRE_LEGACY_REPORTS_TIMEZONE", "Europe/Madrid");

        LegacyReportProperties properties =
                new Binder(
                                ConfigurationPropertySources.from(
                                        new SystemEnvironmentPropertySource("env", environment)))
                        .bindOrCreate("biblivre.legacy-reports", LegacyReportProperties.class);

        assertEquals(ZoneId.of("Europe/Madrid"), properties.zoneId());
    }

    @Test
    void rejectsAnUnknownTimeZone() {
        BindException exception =
                assertThrows(
                        BindException.class,
                        () -> bind(Map.of("biblivre.legacy-reports.timezone", "Mars/Olympus")));

        StringBuilder details = new StringBuilder();
        for (Throwable current = exception; current != null; current = current.getCause()) {
            details.append(current.getMessage()).append('\n');
        }

        assertTrue(
                details.toString().contains("biblivre.legacy-reports.timezone"), details::toString);
        assertTrue(details.toString().contains("Mars/Olympus"), details::toString);
    }
}
