package biblivre.cataloging.isbnlookup;

import static biblivre.cataloging.isbnlookup.MarcAssertions.tags;
import static biblivre.cataloging.isbnlookup.MarcAssertions.values;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.marc4j.marc.Record;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

class CblIsbnMetadataProviderTest {

    // Trimmed from a real response for this ISBN (December 2026).
    private static final String SAPIENS =
            """
            {
              "count": 1,
              "page": 1,
              "results": [
                {
                  "@search.score": 8.73,
                  "PartitionKey": "ISBN_CRM",
                  "RowKey": "9788535933925",
                  "Authors": ["Yuval Noah Harari", "Jorio Dauster"],
                  "Date": "2021-09-30T13:25:44Z",
                  "FormattedKey": "978-85-359-3392-5",
                  "Imprint": "Companhia das Letras",
                  "Subject": "Paleontologia; paleozoologia (Inclui pré-história)",
                  "Title": "Sapiens",
                  "Colection": null,
                  "Countries": ["Israel", "Brasil"],
                  "Veiculacao": "Físico",
                  "Subtitle": "Uma breve história da humanidade",
                  "Profissoes": ["Autor", "Tradutor"],
                  "IdiomasObra": ["português (Brasil)"],
                  "Ano": "2020"
                }
              ]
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

    private CblIsbnMetadataProvider provider(IsbnLookupProperties properties) {
        return new CblIsbnMetadataProvider(properties, RestClient.builder());
    }

    private CblIsbnMetadataProvider provider() {
        return provider(server.properties());
    }

    @Test
    void lookup_mapsPublicationToMarc() {
        server.respond(200, SAPIENS);

        Record record = provider().lookup("9788535933925").orElseThrow();

        assertEquals(List.of("020", "041", "100", "245", "260", "650", "700"), tags(record));
        assertEquals(List.of("9788535933925"), values(record, "020", 'a'));
        assertEquals(List.of("por"), values(record, "041", 'a'));
        assertEquals(List.of("Yuval Noah Harari"), values(record, "100", 'a'));
        assertEquals(List.of("Sapiens"), values(record, "245", 'a'));
        assertEquals(List.of("Uma breve história da humanidade"), values(record, "245", 'b'));
        assertEquals(
                List.of("Yuval Noah Harari (Autor), Jorio Dauster (Tradutor)"),
                values(record, "245", 'c'));
        assertEquals(List.of(), values(record, "260", 'a'));
        assertEquals(List.of("Companhia das Letras"), values(record, "260", 'b'));
        assertEquals(List.of("2020"), values(record, "260", 'c'));
        assertEquals(
                List.of("Paleontologia; paleozoologia (Inclui pré-história)"),
                values(record, "650", 'a'));
        assertEquals(List.of("Jorio Dauster"), values(record, "700", 'a'));
    }

    @Test
    void lookup_postsIsbnSearchWithoutApiKey() throws IOException {
        server.respond(200, SAPIENS);
        IsbnLookupProperties properties = server.properties();
        properties.setApiKey("secret-key");

        provider(properties).lookup("9788535933925");

        assertEquals("POST", server.lastRequestMethod());
        assertEquals("/api/search/isbn", server.lastRequestUri().getPath());
        assertNull(server.lastRequestUri().getQuery());
        assertTrue(server.lastRequestHeader("Content-Type").startsWith("application/json"));
        assertNull(server.lastRequestHeader("Authorization"));

        JsonNode body = new ObjectMapper().readTree(server.lastRequestBody());
        assertEquals("9788535933925", body.get("q").asText());
        assertEquals(1, body.get("page").asInt());
        assertEquals("FormattedKey,RowKey", body.get("searchFields").asText());
        assertEquals("asc", body.get("orderDirection").asText());
        assertEquals(0, body.get("selos").size());
        assertEquals(0, body.get("autores").size());
        assertEquals(0, body.get("titulares").size());
        assertFalse(body.get("serviceAdmin").asBoolean());
        assertFalse(server.lastRequestBody().contains("secret-key"));
    }

    @Test
    void lookup_whenProfessionsDoNotAlign_usesNamesOnly() {
        server.respond(
                200,
                """
                {"results": [{
                  "RowKey": "9788535914849",
                  "Title": "1984",
                  "Imprint": "Companhia das Letras",
                  "Authors": ["George Orwell", "Alexandre Hubner", "Heloisa Jahn"],
                  "Profissoes": ["Autor", "Tradutor"],
                  "Ano": "2009"
                }]}
                """);

        Record record = provider().lookup("9788535914849").orElseThrow();

        assertEquals(
                List.of("George Orwell, Alexandre Hubner, Heloisa Jahn"),
                values(record, "245", 'c'));
        assertEquals(List.of("George Orwell"), values(record, "100", 'a'));
        assertEquals(List.of("Alexandre Hubner", "Heloisa Jahn"), values(record, "700", 'a'));
    }

    @Test
    void lookup_ignoresAssignmentDateAndPlaceholderSubject() {
        server.respond(
                200,
                """
                {"results": [{
                  "RowKey": "9788554149048",
                  "Title": "Vila sapo",
                  "Imprint": "Editora Venas Abiertas",
                  "Authors": ["José Falero"],
                  "Subject": "Assunto não informado",
                  "Date": "2019-01-25T02:00:00Z",
                  "Ano": null,
                  "IdiomasObra": []
                }]}
                """);

        Record record = provider().lookup("9788554149048").orElseThrow();

        assertEquals(List.of("020", "100", "245", "260"), tags(record));
        assertEquals(List.of("Editora Venas Abiertas"), values(record, "260", 'b'));
        assertEquals(List.of(), values(record, "260", 'c'));
        assertEquals(List.of(), values(record, "650", 'a'));
        assertEquals(List.of(), values(record, "041", 'a'));
    }

    @Test
    void lookup_skipsUnusedSubjectAndUsesQueriedIsbnWhenKeysAreMissing() {
        server.respond(
                200,
                """
                {"results": [{
                  "Title": "Sem identificadores",
                  "Subject": "Não Utilizado",
                  "Authors": []
                }]}
                """);

        Record record = provider().lookup("9788535914849").orElseThrow();

        assertEquals(List.of("9788535914849"), values(record, "020", 'a'));
        assertEquals(List.of("020", "245"), tags(record));
    }

    @Test
    void lookup_prefersTheResultForTheQueriedIsbn() {
        server.respond(
                200,
                """
                {"results": [
                  {"RowKey": "9780000000002", "Title": "Outro livro"},
                  {"FormattedKey": "978-85-359-3392-5", "Title": "Sapiens", "Ano": "2020"}
                ]}
                """);

        Record record = provider().lookup("9788535933925").orElseThrow();

        assertEquals(List.of("Sapiens"), values(record, "245", 'a'));
        assertEquals(List.of("9788535933925"), values(record, "020", 'a'));
        assertEquals(List.of("2020"), values(record, "260", 'c'));
    }

    @Test
    void lookup_whenEveryResultNamesAnotherIsbn_returnsEmpty() {
        server.respond(
                200,
                """
                {"results": [
                  {"RowKey": "9780000000002", "Title": "Outro"},
                  {"RowKey": "9788535914849", "Title": "1984"}
                ]}
                """);

        assertTrue(provider().lookup("9788535933925").isEmpty());
    }

    @Test
    void lookup_whenUnknownIsbn_returnsEmpty() {
        server.respond(200, "{\"count\": 0, \"results\": []}");

        assertTrue(provider().lookup("9788535914849").isEmpty());
    }

    @Test
    void lookup_whenTitleMissing_returnsEmpty() {
        server.respond(200, "{\"results\": [{\"RowKey\": \"9788535914849\", \"Title\": \" \"}]}");

        assertTrue(provider().lookup("9788535914849").isEmpty());
    }

    @Test
    void lookup_whenServerFails_throws() {
        server.respond(500, "{}");

        assertThrows(RestClientException.class, () -> provider().lookup("9788535914849"));
    }

    @Test
    void marcLanguage_mapsAgencyNamesToBibliographicCodes() {
        assertEquals("por", CblIsbnMetadataProvider.marcLanguage(List.of("português (Brasil)")));
        assertEquals("eng", CblIsbnMetadataProvider.marcLanguage(List.of("Inglês (EUA)")));
        assertEquals("spa", CblIsbnMetadataProvider.marcLanguage(List.of("castelhano; espanhol")));
        assertEquals("pol", CblIsbnMetadataProvider.marcLanguage(List.of("polaco; polonês")));
        assertEquals(
                "grc",
                CblIsbnMetadataProvider.marcLanguage(List.of("grego antigo\u00A0(até\u00A01453)")));
        assertEquals(
                "hat", CblIsbnMetadataProvider.marcLanguage(List.of("crioulo haitiano; Haitian")));
        assertEquals(
                "por",
                CblIsbnMetadataProvider.marcLanguage(List.of("português (Brasil)", "francês")));
        assertEquals(
                "fre",
                CblIsbnMetadataProvider.marcLanguage(List.of("Línguas atabascanas", "francês")));
        assertEquals("", CblIsbnMetadataProvider.marcLanguage(List.of("nheengatu")));
        assertEquals(
                "",
                CblIsbnMetadataProvider.marcLanguage(
                        List.of("Libras - Língua brasileira de sinais")));
        assertEquals("", CblIsbnMetadataProvider.marcLanguage(null));
    }
}
