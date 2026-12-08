package biblivre.cataloging.isbnlookup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import biblivre.cataloging.isbnlookup.IsbnLookupException.Reason;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.marc4j.marc.MarcFactory;
import org.marc4j.marc.Record;

class IsbnLookupServiceTest {

    private static class FakeProvider implements IsbnMetadataProvider {
        private final String name;
        private final Function<String, Optional<Record>> answer;
        private final AtomicReference<String> lastIsbn = new AtomicReference<>();

        FakeProvider(String name, Function<String, Optional<Record>> answer) {
            this.name = name;
            this.answer = answer;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public Optional<Record> lookup(String isbn) {
            lastIsbn.set(isbn);
            return answer.apply(isbn);
        }
    }

    private static IsbnLookupProperties properties(String provider) {
        IsbnLookupProperties properties = new IsbnLookupProperties();
        properties.setProvider(provider);
        return properties;
    }

    @Test
    void disabledByDefault() {
        IsbnLookupService service =
                new IsbnLookupService(
                        new IsbnLookupProperties(),
                        List.of(new FakeProvider("open-library", isbn -> Optional.empty())));

        assertFalse(service.isEnabled());

        IsbnLookupException exception =
                assertThrows(IsbnLookupException.class, () -> service.lookup("9788535914849"));
        assertEquals(Reason.DISABLED, exception.getReason());
    }

    @Test
    void unknownProvider_failsAtStartupListingAvailableOnes() {
        IllegalStateException exception =
                assertThrows(
                        IllegalStateException.class,
                        () ->
                                new IsbnLookupService(
                                        properties("amazon"),
                                        List.of(
                                                new FakeProvider(
                                                        "open-library", isbn -> Optional.empty()),
                                                new FakeProvider(
                                                        "google-books",
                                                        isbn -> Optional.empty()))));

        assertTrue(exception.getMessage().contains("'amazon'"));
        assertTrue(exception.getMessage().contains("[google-books, open-library]"));
    }

    @Test
    void lookup_normalizesIsbnAndDelegatesToConfiguredProvider() {
        Record record = MarcFactory.newInstance().newRecord();
        FakeProvider other = new FakeProvider("open-library", isbn -> Optional.empty());
        FakeProvider configured = new FakeProvider("google-books", isbn -> Optional.of(record));

        IsbnLookupService service =
                new IsbnLookupService(properties(" Google-Books "), List.of(other, configured));

        IsbnLookupResult result = service.lookup("978-85-359-1484-9");

        assertTrue(service.isEnabled());
        assertEquals("9788535914849", configured.lastIsbn.get());
        assertEquals(null, other.lastIsbn.get());
        assertEquals("9788535914849", result.isbn());
        assertEquals("google-books", result.provider());
        assertSame(record, result.record());
    }

    @Test
    void lookup_rejectsInvalidIsbnWithoutCallingProvider() {
        FakeProvider provider = new FakeProvider("open-library", isbn -> Optional.empty());
        IsbnLookupService service =
                new IsbnLookupService(properties("open-library"), List.of(provider));

        IsbnLookupException exception =
                assertThrows(IsbnLookupException.class, () -> service.lookup("978-85-359-1484-8"));

        assertEquals(Reason.INVALID_ISBN, exception.getReason());
        assertEquals(null, provider.lastIsbn.get());
    }

    @Test
    void lookup_whenProviderHasNoRecord_throwsNotFound() {
        IsbnLookupService service =
                new IsbnLookupService(
                        properties("open-library"),
                        List.of(new FakeProvider("open-library", isbn -> Optional.empty())));

        IsbnLookupException exception =
                assertThrows(IsbnLookupException.class, () -> service.lookup("9788535914849"));

        assertEquals(Reason.NOT_FOUND, exception.getReason());
    }

    @Test
    void lookup_whenProviderFails_throwsUpstreamError() {
        IsbnLookupService service =
                new IsbnLookupService(
                        properties("open-library"),
                        List.of(
                                new FakeProvider(
                                        "open-library",
                                        isbn -> {
                                            throw new IllegalStateException("boom");
                                        })));

        IsbnLookupException exception =
                assertThrows(IsbnLookupException.class, () -> service.lookup("9788535914849"));

        assertEquals(Reason.UPSTREAM_ERROR, exception.getReason());
    }

    private static FakeProvider failing(String name, RuntimeException failure) {
        return new FakeProvider(
                name,
                isbn -> {
                    throw failure;
                });
    }

    @Test
    void lookup_whenFirstProviderFails_usesTheNextOne() {
        Record record = MarcFactory.newInstance().newRecord();
        FakeProvider google =
                failing(
                        "google-books",
                        new IsbnLookupException(Reason.PROVIDER_REJECTED, "HTTP 403"));
        FakeProvider openLibrary = new FakeProvider("open-library", isbn -> Optional.of(record));

        IsbnLookupService service =
                new IsbnLookupService(
                        properties("google-books, open-library"), List.of(openLibrary, google));

        IsbnLookupResult result = service.lookup("9788535914849");

        assertEquals("9788535914849", google.lastIsbn.get());
        assertEquals("open-library", result.provider());
        assertSame(record, result.record());
    }

    @Test
    void lookup_whenFirstProviderDoesNotKnowTheIsbn_usesTheNextOne() {
        Record record = MarcFactory.newInstance().newRecord();
        FakeProvider google = new FakeProvider("google-books", isbn -> Optional.empty());
        FakeProvider openLibrary = new FakeProvider("open-library", isbn -> Optional.of(record));

        IsbnLookupService service =
                new IsbnLookupService(
                        properties("google-books,open-library"), List.of(google, openLibrary));

        assertEquals("open-library", service.lookup("9788535914849").provider());
    }

    @Test
    void lookup_stopsAtTheFirstProviderWithARecord() {
        Record record = MarcFactory.newInstance().newRecord();
        FakeProvider google = new FakeProvider("google-books", isbn -> Optional.of(record));
        FakeProvider openLibrary = new FakeProvider("open-library", isbn -> Optional.empty());

        IsbnLookupService service =
                new IsbnLookupService(
                        properties("google-books,open-library"), List.of(google, openLibrary));

        assertEquals("google-books", service.lookup("9788535914849").provider());
        assertEquals(null, openLibrary.lastIsbn.get());
    }

    @Test
    void lookup_whenEveryProviderFails_throwsTheFirstFailureWithTheOthersSuppressed() {
        IsbnLookupException rejected =
                new IsbnLookupException(Reason.PROVIDER_REJECTED, "HTTP 403");

        IsbnLookupService service =
                new IsbnLookupService(
                        properties("google-books,open-library"),
                        List.of(
                                failing("google-books", rejected),
                                failing("open-library", new IllegalStateException("boom"))));

        IsbnLookupException exception =
                assertThrows(IsbnLookupException.class, () -> service.lookup("9788535914849"));

        assertSame(rejected, exception);
        assertEquals(1, exception.getSuppressed().length);
        assertEquals(
                Reason.UPSTREAM_ERROR,
                ((IsbnLookupException) exception.getSuppressed()[0]).getReason());
    }

    @Test
    void lookup_whenOneProviderFailsAndTheOtherDoesNotKnowTheIsbn_throwsNotFound() {
        IsbnLookupService service =
                new IsbnLookupService(
                        properties("google-books,open-library"),
                        List.of(
                                failing(
                                        "google-books",
                                        new IsbnLookupException(Reason.UPSTREAM_ERROR, "HTTP 503")),
                                new FakeProvider("open-library", isbn -> Optional.empty())));

        IsbnLookupException exception =
                assertThrows(IsbnLookupException.class, () -> service.lookup("9788535914849"));

        assertEquals(Reason.NOT_FOUND, exception.getReason());
    }

    @Test
    void repeatedProviderNames_areTriedOnce() {
        FakeProvider openLibrary = new FakeProvider("open-library", isbn -> Optional.empty());
        List<String> calls = new ArrayList<>();
        FakeProvider counting =
                new FakeProvider(
                        "google-books",
                        isbn -> {
                            calls.add(isbn);
                            return Optional.empty();
                        });

        IsbnLookupService service =
                new IsbnLookupService(
                        properties("google-books,GOOGLE-BOOKS,,open-library"),
                        List.of(counting, openLibrary));

        assertThrows(IsbnLookupException.class, () -> service.lookup("9788535914849"));
        assertEquals(1, calls.size());
    }

    @Test
    void baseUrlWithSeveralProviders_failsAtStartup() {
        IsbnLookupProperties properties = properties("google-books,open-library");
        properties.setBaseUrl("http://proxy.example");

        IllegalStateException exception =
                assertThrows(
                        IllegalStateException.class,
                        () ->
                                new IsbnLookupService(
                                        properties,
                                        List.of(
                                                new FakeProvider(
                                                        "google-books", isbn -> Optional.empty()),
                                                new FakeProvider(
                                                        "open-library",
                                                        isbn -> Optional.empty()))));

        assertTrue(exception.getMessage().contains("base-url"));
    }

    @Test
    void misconfiguredProvider_failsAtStartup() {
        IsbnMetadataProvider misconfigured =
                new FakeProvider("http", isbn -> Optional.empty()) {
                    @Override
                    public Optional<String> configurationError() {
                        return Optional.of("needs a URL");
                    }
                };

        IllegalStateException exception =
                assertThrows(
                        IllegalStateException.class,
                        () -> new IsbnLookupService(properties("http"), List.of(misconfigured)));

        assertEquals("needs a URL", exception.getMessage());
    }

    @Test
    void misconfiguredProviderNotInUse_isIgnored() {
        IsbnMetadataProvider misconfigured =
                new FakeProvider("http", isbn -> Optional.empty()) {
                    @Override
                    public Optional<String> configurationError() {
                        return Optional.of("needs a URL");
                    }
                };

        IsbnLookupService service =
                new IsbnLookupService(
                        properties("open-library"),
                        List.of(
                                misconfigured,
                                new FakeProvider("open-library", isbn -> Optional.empty())));

        assertTrue(service.isEnabled());
    }
}
