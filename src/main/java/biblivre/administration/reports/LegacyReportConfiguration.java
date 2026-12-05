package biblivre.administration.reports;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(LegacyReportProperties.class)
public class LegacyReportConfiguration {

    @Bean
    public LegacyReportDateTimes legacyReportDateTimes(LegacyReportProperties properties) {
        return new LegacyReportDateTimes(properties.zoneId());
    }
}
