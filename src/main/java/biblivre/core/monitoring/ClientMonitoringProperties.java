package biblivre.core.monitoring;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Browser error monitoring (see docs/client-error-monitoring.md). Disabled while {@code dsn} is
 * blank. Bound once at startup through the constructor and registered by {@link
 * ClientMonitoringConfiguration}.
 *
 * @param dsn Sentry-compatible DSN of the GlitchTip project, e.g. https://key@host/1
 * @param environment reported as the event environment, e.g. production or staging
 * @param sampleRate fraction of error events the browser SDK sends (0.0 - 1.0)
 * @param maxEnvelopeBytes largest envelope the tunnel accepts
 * @param clientEnvelopesPerMinute envelopes accepted per client IP per minute
 * @param libraryEnvelopesPerMinute envelopes accepted per minute for one library (schema), so a
 *     flood aimed at one library cannot use up the global budget of the others
 * @param globalEnvelopesPerMinute envelopes accepted per minute across all clients, to cap load on
 *     GlitchTip
 * @param connectTimeout connect timeout for forwarding to GlitchTip
 * @param forwardTimeout overall timeout for forwarding one envelope to GlitchTip
 */
@ConfigurationProperties(prefix = "biblivre.client-monitoring")
public record ClientMonitoringProperties(
        @DefaultValue("") String dsn,
        @DefaultValue("production") String environment,
        @DefaultValue("1.0") double sampleRate,
        @DefaultValue("1048576") int maxEnvelopeBytes,
        @DefaultValue("60") int clientEnvelopesPerMinute,
        @DefaultValue("300") int libraryEnvelopesPerMinute,
        @DefaultValue("1200") int globalEnvelopesPerMinute,
        @DefaultValue("2s") Duration connectTimeout,
        @DefaultValue("10s") Duration forwardTimeout) {}
