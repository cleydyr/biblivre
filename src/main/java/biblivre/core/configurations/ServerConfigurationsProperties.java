package biblivre.core.configurations;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Who controls the configurations that affect the whole server.
 *
 * @param managed when true, libraries can't see or change them: only the global administration can,
 *     and its values apply to every library. False for self-hosted installations, whose library
 *     administrator also runs the server.
 */
@ConfigurationProperties(prefix = "biblivre.configurations")
public record ServerConfigurationsProperties(boolean managed) {}
