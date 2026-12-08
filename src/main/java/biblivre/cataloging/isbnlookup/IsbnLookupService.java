package biblivre.cataloging.isbnlookup;

import biblivre.cataloging.isbnlookup.IsbnLookupException.Reason;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import lombok.extern.slf4j.Slf4j;
import org.marc4j.marc.Record;
import org.springframework.stereotype.Service;

/**
 * Looks up book metadata by ISBN through the providers named in the configuration, in order.
 *
 * <p>When a provider fails or does not know the ISBN, the next one is tried. Every provider failure
 * is logged, including the ones a later provider made up for, so a broken provider (for example an
 * API key the provider no longer accepts) shows up in the logs before users notice.
 */
@Slf4j
@Service
public class IsbnLookupService {
    private final List<IsbnMetadataProvider> providers;

    public IsbnLookupService(
            IsbnLookupProperties properties, List<IsbnMetadataProvider> availableProviders) {
        this.providers =
                properties.isEnabled() ? resolve(properties, availableProviders) : List.of();
    }

    public boolean isEnabled() {
        return !providers.isEmpty();
    }

    public IsbnLookupResult lookup(String rawIsbn) {
        if (!isEnabled()) {
            throw new IsbnLookupException(Reason.DISABLED, "ISBN lookup is disabled");
        }

        String isbn = Isbn.normalize(rawIsbn);

        if (!Isbn.isValid(isbn)) {
            throw new IsbnLookupException(Reason.INVALID_ISBN, "Invalid ISBN");
        }

        boolean someProviderAnswered = false;
        IsbnLookupException firstFailure = null;

        for (IsbnMetadataProvider provider : providers) {
            Optional<Record> record;

            try {
                record = provider.lookup(isbn);
            } catch (IsbnLookupException e) {
                if (e.getReason() == Reason.NOT_FOUND) {
                    someProviderAnswered = true;
                    continue;
                }

                firstFailure = recordFailure(provider, e, firstFailure);
                continue;
            } catch (RuntimeException e) {
                IsbnLookupException failure =
                        new IsbnLookupException(
                                Reason.UPSTREAM_ERROR,
                                "ISBN provider " + provider.name() + " failed",
                                e);

                firstFailure = recordFailure(provider, failure, firstFailure);
                continue;
            }

            if (record.isPresent()) {
                return new IsbnLookupResult(isbn, provider.name(), record.get());
            }

            someProviderAnswered = true;
        }

        if (someProviderAnswered || firstFailure == null) {
            throw new IsbnLookupException(Reason.NOT_FOUND, "ISBN not found");
        }

        throw firstFailure;
    }

    private static IsbnLookupException recordFailure(
            IsbnMetadataProvider provider,
            IsbnLookupException failure,
            IsbnLookupException firstFailure) {
        if (failure.getReason() == Reason.PROVIDER_REJECTED) {
            log.error(
                    "ISBN provider {} rejected the request; check its API key and the key's"
                            + " restrictions: {}",
                    provider.name(),
                    failure.getMessage());
        } else {
            log.warn("ISBN provider {} failed", provider.name(), failure);
        }

        if (firstFailure == null) {
            return failure;
        }

        firstFailure.addSuppressed(failure);

        return firstFailure;
    }

    private static List<IsbnMetadataProvider> resolve(
            IsbnLookupProperties properties, List<IsbnMetadataProvider> availableProviders) {
        Map<String, IsbnMetadataProvider> byName = new TreeMap<>();

        for (IsbnMetadataProvider candidate : availableProviders) {
            byName.put(candidate.name().toLowerCase(Locale.ROOT), candidate);
        }

        List<String> configured = properties.providerNames();
        List<IsbnMetadataProvider> resolved = new ArrayList<>();

        for (String name : configured) {
            IsbnMetadataProvider provider = byName.get(name);

            if (provider == null) {
                throw new IllegalStateException(
                        "Unknown provider '"
                                + name
                                + "' in biblivre.cataloging.isbn-lookup.provider ('"
                                + properties.getProvider()
                                + "'). Use '"
                                + IsbnLookupProperties.DISABLED_PROVIDER
                                + "' or a comma-separated list of "
                                + byName.keySet());
            }

            provider.configurationError()
                    .ifPresent(
                            error -> {
                                throw new IllegalStateException(error);
                            });

            resolved.add(provider);
        }

        if (resolved.size() > 1 && properties.hasBaseUrl()) {
            throw new IllegalStateException(
                    "biblivre.cataloging.isbn-lookup.base-url replaces the URL of every provider;"
                            + " configure a single provider when setting it (configured: "
                            + configured
                            + ")");
        }

        return List.copyOf(resolved);
    }
}
