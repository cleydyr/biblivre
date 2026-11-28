package biblivre.core.monitoring;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registers {@link ClientMonitoringProperties}. A record is bound through its constructor, which
 * component scanning would not do.
 */
@Configuration
@EnableConfigurationProperties(ClientMonitoringProperties.class)
public class ClientMonitoringConfiguration {}
