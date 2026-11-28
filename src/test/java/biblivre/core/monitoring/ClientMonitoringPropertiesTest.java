package biblivre.core.monitoring;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class ClientMonitoringPropertiesTest {

    /**
     * Binds the properties the way Spring Boot does at startup, from {@code key, value} pairs
     * relative to {@code biblivre.client-monitoring}.
     */
    static ClientMonitoringProperties bind(String... keysAndValues) {
        Map<String, String> source = new HashMap<>();

        for (int i = 0; i < keysAndValues.length; i += 2) {
            source.put("biblivre.client-monitoring." + keysAndValues[i], keysAndValues[i + 1]);
        }

        return new Binder(new MapConfigurationPropertySource(source))
                .bindOrCreate("biblivre.client-monitoring", ClientMonitoringProperties.class);
    }

    @Test
    void defaultsApplyWhenNothingIsConfigured() {
        ClientMonitoringProperties properties = bind();

        assertEquals("", properties.dsn());
        assertEquals("production", properties.environment());
        assertEquals(1.0, properties.sampleRate());
        assertEquals(1024 * 1024, properties.maxEnvelopeBytes());
        assertEquals(60, properties.clientEnvelopesPerMinute());
        assertEquals(300, properties.libraryEnvelopesPerMinute());
        assertEquals(1200, properties.globalEnvelopesPerMinute());
        assertEquals(Duration.ofSeconds(2), properties.connectTimeout());
        assertEquals(Duration.ofSeconds(10), properties.forwardTimeout());
    }

    @Test
    void bindsConfiguredValuesInKebabCase() {
        ClientMonitoringProperties properties =
                bind(
                        "dsn", "https://key@errors.example.org/1",
                        "environment", "staging",
                        "sample-rate", "0.25",
                        "client-envelopes-per-minute", "5",
                        "forward-timeout", "3s");

        assertEquals("https://key@errors.example.org/1", properties.dsn());
        assertEquals("staging", properties.environment());
        assertEquals(0.25, properties.sampleRate());
        assertEquals(5, properties.clientEnvelopesPerMinute());
        assertEquals(Duration.ofSeconds(3), properties.forwardTimeout());
        assertEquals(1200, properties.globalEnvelopesPerMinute());
    }

    @Test
    void emptyDsnFromUnsetEnvironmentVariableKeepsMonitoringOff() {
        // application.yml maps the DSN to ${BIBLIVRE_CLIENT_MONITORING_DSN:}, which resolves to "".
        assertEquals("", bind("dsn", "").dsn());
    }
}
