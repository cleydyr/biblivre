package biblivre.core.configurations;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(ServerConfigurationsProperties.class)
class ServerConfigurationsConfiguration {}
