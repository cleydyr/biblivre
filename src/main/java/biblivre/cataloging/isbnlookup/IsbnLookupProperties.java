package biblivre.cataloging.isbnlookup;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "biblivre.cataloging.isbn-lookup")
public class IsbnLookupProperties {
    /** Value of {@link #provider} that turns the lookup off. */
    public static final String DISABLED_PROVIDER = "none";

    /**
     * {@code none} (disabled), or one or more of {@code google-books}, {@code open-library}, {@code
     * cbl}, {@code isbndb} and {@code http}, separated by commas. Providers are tried in order: the
     * next one is used when a provider fails or does not know the ISBN.
     */
    private String provider = DISABLED_PROVIDER;

    /**
     * Credential sent to the provider (Google Books: the {@code key} parameter; ISBNdb: the {@code
     * Authorization} header, required).
     */
    private String apiKey = "";

    /** Overrides the provider's default base URL when set (proxies, tests). */
    private String baseUrl = "";

    /**
     * URL of the service the {@code http} provider calls ({@code GET {url}/isbn/{isbn}}). Unlike
     * {@link #baseUrl}, it applies to that provider only, so it can be combined with others.
     */
    private String httpBaseUrl = "";

    private Duration connectTimeout = Duration.ofSeconds(2);

    private Duration readTimeout = Duration.ofSeconds(5);

    public boolean isEnabled() {
        return provider != null
                && !provider.isBlank()
                && !DISABLED_PROVIDER.equalsIgnoreCase(provider.trim());
    }

    /** Configured provider names, lower-cased, without blanks or repetitions, in order. */
    public List<String> providerNames() {
        if (!isEnabled()) {
            return List.of();
        }

        Set<String> names = new LinkedHashSet<>();

        for (String name : provider.split(",")) {
            String normalized = name.trim().toLowerCase(Locale.ROOT);

            if (!normalized.isEmpty()) {
                names.add(normalized);
            }
        }

        return List.copyOf(names);
    }

    public boolean hasBaseUrl() {
        return baseUrl != null && !baseUrl.isBlank();
    }

    public boolean hasHttpBaseUrl() {
        return httpBaseUrl != null && !httpBaseUrl.isBlank();
    }

    public boolean hasApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }

    String baseUrlOr(String defaultBaseUrl) {
        return hasBaseUrl() ? baseUrl : defaultBaseUrl;
    }
}
