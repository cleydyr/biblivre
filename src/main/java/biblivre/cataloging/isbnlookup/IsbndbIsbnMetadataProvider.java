package biblivre.cataloging.isbnlookup;

import biblivre.cataloging.isbnlookup.IsbnLookupException.Reason;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.marc4j.marc.Record;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * ISBNdb API v2 ({@code GET /book/{isbn}}).
 *
 * <p>Requires a paid subscription key in {@code biblivre.cataloging.isbn-lookup.api-key}, sent in
 * the {@code Authorization} header. Plans above Basic use another host (e.g. {@code
 * https://api.premium.isbndb.com}); set it in {@code biblivre.cataloging.isbn-lookup.base-url}.
 */
@Component
public class IsbndbIsbnMetadataProvider implements IsbnMetadataProvider {
    public static final String NAME = "isbndb";

    static final String DEFAULT_BASE_URL = "https://api2.isbndb.com";

    private static final Pattern HTML_LINE_BREAK = Pattern.compile("(?i)<\\s*(br|/p)\\s*/?\\s*>");

    private static final Pattern HTML_TAG = Pattern.compile("<[^>]+>");

    private final IsbnLookupProperties properties;
    private final RestClient restClient;

    public IsbndbIsbnMetadataProvider(
            IsbnLookupProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient =
                IsbnLookupRestClients.create(restClientBuilder, properties, DEFAULT_BASE_URL);
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Optional<Record> lookup(String isbn) {
        if (!properties.hasApiKey()) {
            throw new IsbnLookupException(
                    Reason.PROVIDER_REJECTED,
                    "ISBNdb requires biblivre.cataloging.isbn-lookup.api-key (none configured)");
        }

        BookResponse response;

        try {
            response =
                    restClient
                            .get()
                            .uri("/book/{isbn}", isbn)
                            .header(HttpHeaders.AUTHORIZATION, properties.getApiKey())
                            .retrieve()
                            .body(BookResponse.class);
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden e) {
            // 401/403: the key is invalid or the subscription lapsed; retrying will not help.
            throw new IsbnLookupException(
                    Reason.PROVIDER_REJECTED, "ISBNdb answered HTTP " + e.getStatusCode().value());
        }

        if (response == null || response.book() == null || isBlank(response.book().title())) {
            return Optional.empty();
        }

        return Optional.of(BookMetadataMarcMapper.toRecord(toBookMetadata(isbn, response.book())));
    }

    private static BookMetadata toBookMetadata(String queriedIsbn, Book book) {
        List<String> authors = book.authors() == null ? List.of() : book.authors();

        return new BookMetadata(
                isBlank(book.isbn13()) ? queriedIsbn : book.isbn13(),
                book.title(),
                "",
                String.join(", ", authors),
                authors,
                book.edition(),
                "",
                book.publisher(),
                BookMetadataMarcMapper.extractYear(book.datePublished()),
                book.pages(),
                BookMetadataMarcMapper.toMarcLanguage(
                        book.language() == null ? null : book.language().replace('_', '-')),
                toPlainText(isBlank(book.synopsis()) ? book.overview() : book.synopsis()),
                book.subjects());
    }

    /** ISBNdb synopses often carry HTML markup; keep line breaks, drop the rest. */
    static String toPlainText(String html) {
        if (html == null) {
            return "";
        }

        String text = HTML_LINE_BREAK.matcher(html).replaceAll("\n");
        text = HTML_TAG.matcher(text).replaceAll("");
        text =
                text.replace("&nbsp;", " ")
                        .replace("&quot;", "\"")
                        .replace("&#39;", "'")
                        .replace("&lt;", "<")
                        .replace("&gt;", ">")
                        .replace("&amp;", "&");

        return text.replaceAll("[ \\t]+", " ").replaceAll("\\s*\\n\\s*", "\n").trim();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record BookResponse(Book book) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Book(
            String title,
            String isbn13,
            List<String> authors,
            String publisher,
            String edition,
            String language,
            @JsonProperty("date_published") String datePublished,
            Integer pages,
            String synopsis,
            String overview,
            List<String> subjects) {}
}
