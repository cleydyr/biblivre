package biblivre.login;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(InitialAdminPasswordProperties.class)
class InitialAdminPasswordConfiguration {}
