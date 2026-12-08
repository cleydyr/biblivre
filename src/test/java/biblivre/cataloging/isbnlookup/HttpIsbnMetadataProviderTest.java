package biblivre.cataloging.isbnlookup;

import static biblivre.cataloging.isbnlookup.MarcAssertions.single;
import static biblivre.cataloging.isbnlookup.MarcAssertions.tags;
import static biblivre.cataloging.isbnlookup.MarcAssertions.values;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.marc4j.marc.DataField;
import org.marc4j.marc.Record;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

class HttpIsbnMetadataProviderTest {

    // A real response for this ISBN (December 2026), with the cover image shortened.
    private static final String CANDOMBLE =
            """
            {"consulta": "9788534704236", "total": 1, "resultados": [{"codigo": "270540",\
             "titulo": "O candomblé bem explicado : (nações bantu, iorubá e fon)",\
             "url": "https://acervo.bn.gov.br/Sophia_Web/Acervo/Detalhe/270540",\
             "marc": "000 00798cam a22002657  4500\\n001 000270540\\n003 BR-RjBN\\n\
            005 20260413141901.0\\n008 110323s2009    rjb           000 0 por \\n\
            020 __ |a 9788534704236 (broch.)\\n035 __ |a 2011032309530721med\\n\
            040 __ |a BR-RjBN |b por\\n082 04 |a 299.673 |2 22\\n092 __ |a II-210,4,34\\n\
            100 1_ |a Maurício, George. |0 http://viaf.org/viaf/56351016\\n\
            245 12 |a O candomblé bem explicado : |b (nações bantu, iorubá e fon) /\
             |c Odé Kileuy & Vera de Oxaguiã ; organizador: Marcelo Barros. -\\n\
            246 32 |a Nações bantu, iorubá e fon.\\n\
            260 __ |a Rio de Janeiro : |b Pallas, |c 2009.\\n300 __ |a 367p. |c 23cm.\\n\
            504 __ |a Bibliografia: p.[365]-367.\\n595 __ |a BNB |c 02/11\\n\
            650 04 |a Candomblé.\\n700 1_ |a Vera, |c de Oxaguiã\\n\
            700 1_ |a Barros, Marcelo |c (Ogã)\\n852 __ |a Obras Gerais\\n\
            949 __ |a 1.319.095 DL 24/03/2011\\n990 __ |a Livro",\
             "capa": {"url": "https://acervo.bn.gov.br/Sophia_Web/capa/capa/270540",\
             "tipo": "image/jpeg", "conteudo_base64": "/9j/4AAQ"}}]}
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

    private HttpIsbnMetadataProvider provider() {
        IsbnLookupProperties properties = new IsbnLookupProperties();
        properties.setHttpBaseUrl(server.baseUrl());

        return new HttpIsbnMetadataProvider(properties, RestClient.builder());
    }

    private static String response(String... marcs) {
        List<String> results =
                List.of(marcs).stream()
                        .map(marc -> "{\"marc\": \"" + marc.replace("\n", "\\n") + "\"}")
                        .toList();

        return "{\"resultados\": [" + String.join(",", results) + "]}";
    }

    @Test
    void lookup_requestsIsbnPath() {
        server.respond(200, CANDOMBLE);

        provider().lookup("9788534704236");

        assertEquals("GET", server.lastRequestMethod());
        assertEquals("/isbn/9788534704236", server.lastRequestUri().toString());
    }

    @Test
    void lookup_keepsBibliographicFieldsOfTheMarcText() {
        server.respond(200, CANDOMBLE);

        Record record = provider().lookup("9788534704236").orElseThrow();

        assertEquals(
                List.of(
                        "020", "035", "040", "082", "100", "245", "246", "260", "300", "504", "650",
                        "700", "700"),
                tags(record));
        assertEquals(List.of("9788534704236 (broch.)"), values(record, "020", 'a'));
        assertEquals(List.of("Maurício, George."), values(record, "100", 'a'));
        assertEquals(List.of("O candomblé bem explicado :"), values(record, "245", 'a'));
        assertEquals(List.of("(nações bantu, iorubá e fon) /"), values(record, "245", 'b'));
        assertEquals(List.of("Pallas,"), values(record, "260", 'b'));
        assertEquals(List.of("Vera,", "Barros, Marcelo"), values(record, "700", 'a'));
        assertEquals(List.of("de Oxaguiã", "(Ogã)"), values(record, "700", 'c'));
    }

    @Test
    void lookup_leaderWithBlankRecordLength_isRead() {
        server.respond(
                200,
                response(
                        "000      nam a22     4a 4500\n"
                                + "020 __ |a 9788583110149\n"
                                + "245 10 |a Um título"));

        Record record = provider().lookup("9788583110149").orElseThrow();

        assertEquals(List.of("Um título"), values(record, "245", 'a'));
    }

    @Test
    void lookup_readsIndicators() {
        server.respond(200, CANDOMBLE);

        Record record = provider().lookup("9788534704236").orElseThrow();

        DataField title = single(record, "245");
        assertEquals('1', title.getIndicator1());
        assertEquals('2', title.getIndicator2());

        DataField author = single(record, "100");
        assertEquals('1', author.getIndicator1());
        assertEquals(' ', author.getIndicator2());
    }

    @Test
    void lookup_dropsTheSourceLibrarysControlAndLocalFields() {
        server.respond(200, CANDOMBLE);

        Record record = provider().lookup("9788534704236").orElseThrow();

        assertTrue(record.getControlFields().isEmpty());
        assertFalse(tags(record).contains("092"));
        assertFalse(tags(record).contains("595"));
        assertFalse(tags(record).contains("852"));
        assertFalse(tags(record).contains("949"));
        assertFalse(tags(record).contains("990"));
    }

    @Test
    void lookup_noResults_isEmpty() {
        server.respond(200, "{\"consulta\": \"9788534704236\", \"total\": 0, \"resultados\": []}");

        assertEquals(Optional.empty(), provider().lookup("9788534704236"));
    }

    @Test
    void lookup_severalResults_prefersTheOneWithTheIsbn() {
        server.respond(
                200,
                response(
                        "020 __ |a 9788535914849\n245 10 |a Outro",
                        "020 __ |a 85-347-0423-X\n020 __ |a 978-85-347-0423-6 (broch.)\n"
                                + "245 10 |a Certo"));

        Record record = provider().lookup("9788534704236").orElseThrow();

        assertEquals(List.of("Certo"), values(record, "245", 'a'));
    }

    @Test
    void lookup_matchesIsbn10AgainstIsbn13() {
        server.respond(200, response("020 __ |a 8535914846\n245 10 |a Certo"));

        assertTrue(provider().lookup("9788535914849").isPresent());
    }

    @Test
    void lookup_soleResultWithoutIsbn_isKept() {
        server.respond(200, response("245 10 |a Sem ISBN"));

        assertTrue(provider().lookup("9788534704236").isPresent());
    }

    @Test
    void lookup_resultsForOtherIsbns_isEmpty() {
        server.respond(200, response("020 __ |a 9788535914849\n245 10 |a Outro"));

        assertEquals(Optional.empty(), provider().lookup("9788534704236"));
    }

    @Test
    void lookup_blankMarc_isEmpty() {
        server.respond(200, "{\"resultados\": [{\"marc\": \"\"}, {\"codigo\": \"1\"}]}");

        assertEquals(Optional.empty(), provider().lookup("9788534704236"));
    }

    @Test
    void lookup_serverError_throws() {
        server.respond(500, "{}");

        assertThrows(RestClientException.class, () -> provider().lookup("9788534704236"));
    }

    @Test
    void configurationError_withoutUrl_namesTheProperty() {
        HttpIsbnMetadataProvider provider =
                new HttpIsbnMetadataProvider(new IsbnLookupProperties(), RestClient.builder());

        assertTrue(provider.configurationError().orElseThrow().contains("http-base-url"));
    }

    @Test
    void configurationError_withUrl_isEmpty() {
        assertEquals(Optional.empty(), provider().configurationError());
    }
}
