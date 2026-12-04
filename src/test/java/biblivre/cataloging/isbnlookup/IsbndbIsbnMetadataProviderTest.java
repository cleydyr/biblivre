package biblivre.cataloging.isbnlookup;

import static biblivre.cataloging.isbnlookup.MarcAssertions.values;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.marc4j.marc.Record;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

class IsbndbIsbnMetadataProviderTest {

    private static final String BOOK =
            """
            {
              "book": {
                "title": "1984",
                "title_long": "1984: Edição especial",
                "isbn": "8535914846",
                "isbn13": "9788535914849",
                "isbn10": "8535914846",
                "dewey_decimal": ["823"],
                "binding": "Paperback",
                "publisher": "Companhia das Letras",
                "language": "pt_BR",
                "date_published": "2009-07",
                "edition": "1ª edição",
                "pages": 416,
                "image": "https://images.isbndb.com/covers/x.jpg",
                "synopsis": "<p>Distopia <b>clássica</b> sobre vigilância.</p><p>Tradução de Heloisa Jahn &amp; outros.</p>",
                "authors": ["George Orwell", "Heloisa Jahn"],
                "subjects": ["Fiction", "Dystopias"]
              }
            }
            """;

    private StubHttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = new StubHttpServer();
    }

    @AfterEach
    void stopServer() {
        server.close();
    }

    private IsbnLookupProperties propertiesWithKey() {
        IsbnLookupProperties properties = server.properties();
        properties.setApiKey("secret-key");
        return properties;
    }

    private IsbndbIsbnMetadataProvider provider(IsbnLookupProperties properties) {
        return new IsbndbIsbnMetadataProvider(properties, RestClient.builder());
    }

    @Test
    void lookup_mapsBookToMarc() {
        server.respond(200, BOOK);

        Record record = provider(propertiesWithKey()).lookup("8535914846").orElseThrow();

        assertEquals(List.of("9788535914849"), values(record, "020", 'a'));
        assertEquals(List.of("por"), values(record, "041", 'a'));
        assertEquals(List.of("George Orwell"), values(record, "100", 'a'));
        assertEquals(List.of("1984"), values(record, "245", 'a'));
        assertEquals(List.of("George Orwell, Heloisa Jahn"), values(record, "245", 'c'));
        assertEquals(List.of("1ª edição"), values(record, "250", 'a'));
        assertEquals(List.of("Companhia das Letras"), values(record, "260", 'b'));
        assertEquals(List.of("2009"), values(record, "260", 'c'));
        assertEquals(List.of("416 p."), values(record, "300", 'a'));
        assertEquals(
                List.of(
                        "Distopia clássica sobre vigilância.\n"
                                + "Tradução de Heloisa Jahn & outros."),
                values(record, "520", 'a'));
        assertEquals(List.of("Fiction", "Dystopias"), values(record, "650", 'a'));
        assertEquals(List.of("Heloisa Jahn"), values(record, "700", 'a'));
    }

    @Test
    void lookup_sendsApiKeyInAuthorizationHeader() {
        server.respond(200, BOOK);

        provider(propertiesWithKey()).lookup("9788535914849");

        assertEquals("/book/9788535914849", server.lastRequestUri().getPath());
        assertNull(server.lastRequestUri().getQuery());
        assertEquals("secret-key", server.lastRequestHeader("Authorization"));
    }

    @Test
    void lookup_withoutApiKey_failsWithoutCallingIsbndb() {
        server.respond(200, BOOK);

        IsbnLookupException exception =
                assertThrows(
                        IsbnLookupException.class,
                        () -> provider(server.properties()).lookup("9788535914849"));

        assertEquals(IsbnLookupException.Reason.PROVIDER_REJECTED, exception.getReason());
        assertNull(server.lastRequestUri());
    }

    @Test
    void lookup_whenKeyRefused_throwsProviderRejected() {
        server.respond(401, "{\"message\": \"Unauthorized\"}");

        IsbnLookupException exception =
                assertThrows(
                        IsbnLookupException.class,
                        () -> provider(propertiesWithKey()).lookup("9788535914849"));

        assertEquals(IsbnLookupException.Reason.PROVIDER_REJECTED, exception.getReason());
        assertFalse(exception.getMessage().contains("secret-key"), exception.getMessage());
    }

    @Test
    void lookup_whenNotFound_returnsEmpty() {
        server.respond(404, "{\"errorType\": \"NotFound\", \"errorMessage\": \"Not Found\"}");

        assertTrue(provider(propertiesWithKey()).lookup("9788535914849").isEmpty());
    }

    @Test
    void lookup_whenQuotaExceeded_throws() {
        server.respond(429, "{\"message\": \"Too Many Requests\"}");

        assertThrows(
                RestClientException.class,
                () -> provider(propertiesWithKey()).lookup("9788535914849"));
    }

    @Test
    void lookup_fallsBackToQueriedIsbnAndOverview() {
        server.respond(
                200,
                """
                {"book": {"title": "Sem identificadores", "overview": "Resumo antigo."}}
                """);

        Record record = provider(propertiesWithKey()).lookup("0140328726").orElseThrow();

        assertEquals(List.of("0140328726"), values(record, "020", 'a'));
        assertEquals(List.of("Sem identificadores"), values(record, "245", 'a'));
        assertEquals(List.of("Resumo antigo."), values(record, "520", 'a'));
    }

    @Test
    void lookup_whenBookHasNoTitle_returnsEmpty() {
        server.respond(200, "{\"book\": {\"isbn13\": \"9788535914849\"}}");

        assertTrue(provider(propertiesWithKey()).lookup("9788535914849").isEmpty());
    }
}
