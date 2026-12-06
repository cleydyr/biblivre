package biblivre.cataloging.isbnlookup;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.marc4j.marc.Record;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Public ISBN search of the Câmara Brasileira do Livro, the Brazilian ISBN agency.
 *
 * <p>Needs no key. {@code POST /api/search/isbn} sends the ISBN in {@code q}, the same request the
 * agency's catalog at {@code cblservicos.org.br} sends. The publication year is {@code Ano}; {@code
 * Date} is when the ISBN was assigned. {@code Countries} is not the place of publication.
 */
@Component
public class CblIsbnMetadataProvider implements IsbnMetadataProvider {
    public static final String NAME = "cbl";

    static final String DEFAULT_BASE_URL = "https://cblservicosprod2025.azurewebsites.net";

    private static final String SEARCH_PATH = "/api/search/isbn";

    /**
     * Accent-folded language names, as the agency writes them (region in parentheses removed), to
     * ISO 639-2/B. Names without a bibliographic code (for example Nheengatu, Libras) are omitted,
     * so the field stays blank instead of carrying free text.
     */
    private static final Map<String, String> LANGUAGE_CODES =
            Map.ofEntries(
                    Map.entry("alemao", "ger"),
                    Map.entry("arabe", "ara"),
                    Map.entry("armenio", "arm"),
                    Map.entry("castelhano", "spa"),
                    Map.entry("chines", "chi"),
                    Map.entry("coreano", "kor"),
                    Map.entry("crioulo haitiano", "hat"),
                    Map.entry("croata", "hrv"),
                    Map.entry("espanhol", "spa"),
                    Map.entry("esperanto", "epo"),
                    Map.entry("finlandes", "fin"),
                    Map.entry("frances", "fre"),
                    Map.entry("galego", "glg"),
                    Map.entry("grego", "gre"),
                    Map.entry("grego antigo", "grc"),
                    Map.entry("guarani", "grn"),
                    Map.entry("haitian", "hat"),
                    Map.entry("hebraico", "heb"),
                    Map.entry("holandes", "dut"),
                    Map.entry("hungaro", "hun"),
                    Map.entry("ingles", "eng"),
                    Map.entry("ioruba", "yor"),
                    Map.entry("italiano", "ita"),
                    Map.entry("japones", "jpn"),
                    Map.entry("latim", "lat"),
                    Map.entry("polaco", "pol"),
                    Map.entry("polones", "pol"),
                    Map.entry("portugues", "por"),
                    Map.entry("romeno", "rum"),
                    Map.entry("russo", "rus"),
                    Map.entry("tupi", "tup"));

    /** Values the agency stores when the publisher did not inform a subject. */
    private static final Set<String> SUBJECT_PLACEHOLDERS =
            Set.of("assunto nao informado", "nao utilizado");

    private final RestClient restClient;

    public CblIsbnMetadataProvider(
            IsbnLookupProperties properties, RestClient.Builder restClientBuilder) {
        this.restClient =
                IsbnLookupRestClients.create(restClientBuilder, properties, DEFAULT_BASE_URL);
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Optional<Record> lookup(String isbn) {
        SearchResponse response =
                restClient
                        .post()
                        .uri(SEARCH_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .body(searchRequest(isbn))
                        .retrieve()
                        .body(SearchResponse.class);

        Publication publication = select(response, isbn);

        if (publication == null || isBlank(publication.title())) {
            return Optional.empty();
        }

        return Optional.of(BookMetadataMarcMapper.toRecord(toBookMetadata(isbn, publication)));
    }

    /**
     * First language the agency names that has an ISO 639-2/B code. A label may list synonyms
     * separated by {@code ;} ({@code castelhano; espanhol}).
     */
    static String marcLanguage(List<String> labels) {
        if (labels == null) {
            return "";
        }

        for (String label : labels) {
            if (label == null) {
                continue;
            }

            for (String synonym : label.split(";")) {
                String code = LANGUAGE_CODES.get(languageKey(synonym));

                if (code != null) {
                    return code;
                }
            }
        }

        return "";
    }

    private static SearchRequest searchRequest(String isbn) {
        return new SearchRequest(
                isbn, 1, "FormattedKey,RowKey", "asc", List.of(), List.of(), List.of(), false);
    }

    /**
     * Prefers the result whose ISBN is the one asked for. A single result with no usable ISBN is
     * kept; several results that all name some other ISBN are not.
     */
    private static Publication select(SearchResponse response, String queriedIsbn) {
        if (response == null || response.results() == null || response.results().isEmpty()) {
            return null;
        }

        String expected = Isbn.toIsbn13(queriedIsbn);

        for (Publication publication : response.results()) {
            if (expected.equals(isbn13(publication))) {
                return publication;
            }
        }

        Publication sole = response.results().size() == 1 ? response.results().get(0) : null;

        if (sole != null && isbn13(sole).isEmpty()) {
            return sole;
        }

        return null;
    }

    private static BookMetadata toBookMetadata(String queriedIsbn, Publication publication) {
        List<Contributor> contributors =
                contributors(publication.authors(), publication.professions());
        String recordedIsbn = isbn13(publication);

        return new BookMetadata(
                recordedIsbn.isEmpty() ? queriedIsbn : recordedIsbn,
                publication.title(),
                publication.subtitle(),
                statementOfResponsibility(contributors),
                contributors.stream().map(Contributor::name).toList(),
                "",
                "",
                publication.imprint(),
                BookMetadataMarcMapper.extractYear(publication.year()),
                null,
                marcLanguage(publication.languages()),
                "",
                subjects(publication.subject()));
    }

    /**
     * Professions line up with authors by index. When the lists differ in length the roles are
     * dropped, because pairing them would assign a function to the wrong person.
     */
    private static List<Contributor> contributors(List<String> authors, List<String> professions) {
        if (authors == null) {
            return List.of();
        }

        boolean aligned = professions != null && professions.size() == authors.size();
        List<Contributor> contributors = new ArrayList<>();

        for (int i = 0; i < authors.size(); i++) {
            String name = authors.get(i);

            if (isBlank(name)) {
                continue;
            }

            String role = "";

            if (aligned && !isBlank(professions.get(i))) {
                role = professions.get(i).trim();
            }

            contributors.add(new Contributor(name.trim(), role));
        }

        return contributors;
    }

    private static String statementOfResponsibility(List<Contributor> contributors) {
        List<String> parts = new ArrayList<>();

        for (Contributor contributor : contributors) {
            parts.add(
                    contributor.role().isEmpty()
                            ? contributor.name()
                            : contributor.name() + " (" + contributor.role() + ")");
        }

        return String.join(", ", parts);
    }

    private static List<String> subjects(String subject) {
        if (isBlank(subject) || SUBJECT_PLACEHOLDERS.contains(languageKey(subject))) {
            return List.of();
        }

        return List.of(subject.trim());
    }

    /** ISBN-13 from {@code RowKey} or {@code FormattedKey}, or blank when neither is valid. */
    private static String isbn13(Publication publication) {
        for (String candidate : new String[] {publication.rowKey(), publication.formattedKey()}) {
            String normalized = Isbn.normalize(candidate);

            if (Isbn.isValid(normalized)) {
                return Isbn.toIsbn13(normalized);
            }
        }

        return "";
    }

    /** Lower-case, accent-folded label, without a parenthetical region ({@code (Brasil)}). */
    private static String languageKey(String value) {
        String withoutRegion = value.replace('\u00A0', ' ');
        int parenthesis = withoutRegion.indexOf('(');

        if (parenthesis >= 0) {
            withoutRegion = withoutRegion.substring(0, parenthesis);
        }

        String decomposed =
                Normalizer.normalize(withoutRegion, Normalizer.Form.NFD).replaceAll("\\p{M}", "");

        return decomposed.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record SearchRequest(
            String q,
            int page,
            String searchFields,
            String orderDirection,
            List<String> selos,
            List<String> autores,
            List<String> titulares,
            boolean serviceAdmin) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SearchResponse(List<Publication> results) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Publication(
            @JsonProperty("RowKey") String rowKey,
            @JsonProperty("FormattedKey") String formattedKey,
            @JsonProperty("Title") String title,
            @JsonProperty("Subtitle") String subtitle,
            @JsonProperty("Authors") List<String> authors,
            @JsonProperty("Profissoes") List<String> professions,
            @JsonProperty("Imprint") String imprint,
            @JsonProperty("Ano") String year,
            @JsonProperty("IdiomasObra") List<String> languages,
            @JsonProperty("Subject") String subject) {}

    private record Contributor(String name, String role) {}
}
