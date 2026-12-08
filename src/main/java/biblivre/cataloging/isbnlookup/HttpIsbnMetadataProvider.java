package biblivre.cataloging.isbnlookup;

import biblivre.marc.MarcUtils;
import biblivre.marc.MaterialType;
import biblivre.marc.RecordStatus;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.marc4j.marc.DataField;
import org.marc4j.marc.MarcFactory;
import org.marc4j.marc.Record;
import org.marc4j.marc.Subfield;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * A self-hosted HTTP service that answers {@code GET /isbn/{isbn}} with MARC21 records in text
 * form.
 *
 * <p>The service has no public address, so its URL comes from {@code
 * biblivre.cataloging.isbn-lookup.http-base-url}. The answer is a JSON object whose {@code
 * resultados} array carries one object per record, each with the record in {@code marc}: one field
 * per line, as {@code 245 12 |a Title |c Author} ({@code _} for a blank indicator, {@code 000} for
 * the leader). Other properties, such as the cover image, are ignored.
 *
 * <p>The record describes another library's copy, so its control number (001, 003, 005), holdings
 * (852) and local fields (09X, 59X, 69X, 9XX) are left out.
 */
@Component
public class HttpIsbnMetadataProvider implements IsbnMetadataProvider {
    public static final String NAME = "http";

    private static final String ISBN_TAG = "020";

    private final IsbnLookupProperties properties;

    private final RestClient restClient;

    public HttpIsbnMetadataProvider(
            IsbnLookupProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient =
                IsbnLookupRestClients.create(
                        restClientBuilder, properties, properties.getHttpBaseUrl());
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Optional<String> configurationError() {
        if (properties.hasHttpBaseUrl() || properties.hasBaseUrl()) {
            return Optional.empty();
        }

        return Optional.of(
                "Provider '"
                        + NAME
                        + "' needs the URL of the service in"
                        + " biblivre.cataloging.isbn-lookup.http-base-url");
    }

    @Override
    public Optional<Record> lookup(String isbn) {
        SearchResponse response =
                restClient
                        .get()
                        .uri("/isbn/{isbn}", isbn)
                        .accept(MediaType.APPLICATION_JSON)
                        .retrieve()
                        .body(SearchResponse.class);

        return Optional.ofNullable(select(parse(response), isbn));
    }

    private static List<Record> parse(SearchResponse response) {
        if (response == null || response.resultados() == null) {
            return List.of();
        }

        List<Record> records = new ArrayList<>();

        for (Result result : response.resultados()) {
            if (result == null || result.marc() == null || result.marc().isBlank()) {
                continue;
            }

            Record record = toRecord(result.marc());

            if (!record.getDataFields().isEmpty()) {
                records.add(record);
            }
        }

        return records;
    }

    /**
     * Prefers the record whose 020 names the ISBN asked for. A single record without a usable ISBN
     * is kept; records that all name some other ISBN are not.
     */
    private static Record select(List<Record> records, String queriedIsbn) {
        String expected = Isbn.toIsbn13(queriedIsbn);

        for (Record record : records) {
            if (isbn13s(record).contains(expected)) {
                return record;
            }
        }

        if (records.size() == 1 && isbn13s(records.get(0)).isEmpty()) {
            return records.get(0);
        }

        return null;
    }

    private static Record toRecord(String marc) {
        Record parsed = MarcUtils.marcToRecord(marc, MaterialType.BOOK, RecordStatus.NEW);
        Record record =
                MarcFactory.newInstance()
                        .newRecord(
                                MarcUtils.createBasicLeader(MaterialType.BOOK, RecordStatus.NEW));

        for (DataField field : parsed.getDataFields()) {
            if (!isLocal(field.getTag()) && !field.getSubfields().isEmpty()) {
                record.addVariableField(field);
            }
        }

        return record;
    }

    /** Holdings (852) and the blocks MARC21 reserves for local use (09X, 59X, 69X, 9XX). */
    private static boolean isLocal(String tag) {
        return tag.equals("852")
                || tag.startsWith("9")
                || tag.startsWith("09")
                || tag.startsWith("59")
                || tag.startsWith("69");
    }

    /** ISBN-13 of every valid 020 $a, which may carry a qualifier ({@code (broch.)}). */
    private static List<String> isbn13s(Record record) {
        List<String> isbns = new ArrayList<>();

        for (DataField field : record.getDataFields()) {
            if (!field.getTag().equals(ISBN_TAG)) {
                continue;
            }

            for (Subfield subfield : field.getSubfields('a')) {
                String normalized = Isbn.normalize(subfield.getData().replaceAll("\\(.*", ""));

                if (Isbn.isValid(normalized)) {
                    isbns.add(Isbn.toIsbn13(normalized));
                }
            }
        }

        return isbns;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record SearchResponse(List<Result> resultados) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Result(String marc) {}
}
