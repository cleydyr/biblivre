package biblivre.login;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Password the administrator of a new installation starts with. Override with env {@code
 * BIBLIVRE_INITIAL_ADMIN_PASSWORD}.
 *
 * <p>It is only used for the global schema and the single library, never for a library created
 * later: a password shared by several libraries would let one claim another. Blank means a random
 * password, written to the server log.
 *
 * @param initialAdminPassword the password, or blank
 */
@ConfigurationProperties(prefix = "biblivre")
public record InitialAdminPasswordProperties(String initialAdminPassword) {}
