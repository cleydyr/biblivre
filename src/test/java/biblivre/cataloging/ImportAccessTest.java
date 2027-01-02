package biblivre.cataloging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import biblivre.AbstractContainerDatabaseTest;
import biblivre.TestDatasourceConfiguration;
import biblivre.cataloging.authorities.AuthoritiesRecordBO;
import biblivre.cataloging.bibliographic.BiblioRecordBO;
import biblivre.cataloging.enums.RecordType;
import biblivre.cataloging.vocabulary.VocabularyRecordBO;
import biblivre.core.ExtendedRequest;
import biblivre.core.ExtendedResponse;
import biblivre.core.HandlerContext;
import biblivre.core.HandlerContextThreadLocal;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.auth.AuthorizationPoints;
import biblivre.core.enums.ActionResult;
import biblivre.core.exceptions.AuthorizationException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Imports records of each catalog, by who may or may not save in it. */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Import({TestDatasourceConfiguration.class})
@ActiveProfiles("test")
class ImportAccessTest extends AbstractContainerDatabaseTest {
    private static final String BOOK = marc("01258nam a2200217 a 4500");
    private static final String AUTHORITY = marc("01258nz  a2200217 a 4500");
    private static final String TERM = marc("01258nw  a2200217 a 4500");
    private static final String HOLDING = marc("01258nu  a2200217 a 4500");

    private static final Map<RecordType, String> PERMISSIONS =
            Map.of(
                    RecordType.BIBLIO, "CATALOGING_BIBLIOGRAPHIC_SAVE",
                    RecordType.AUTHORITIES, "CATALOGING_AUTHORITIES_SAVE",
                    RecordType.VOCABULARY, "CATALOGING_VOCABULARY_SAVE");

    private static final List<RecordType> CATALOGS =
            List.of(RecordType.BIBLIO, RecordType.AUTHORITIES, RecordType.VOCABULARY);

    @Autowired private Handler handler;
    @Autowired private ImportBO importBO;
    @Autowired private DataSource dataSource;
    @Autowired private BiblioRecordBO biblioRecordBO;
    @Autowired private AuthoritiesRecordBO authoritiesRecordBO;
    @Autowired private VocabularyRecordBO vocabularyRecordBO;

    private List<Set<Integer>> initialIds;

    @BeforeEach
    void readInitialIds() throws SQLException {
        SchemaThreadLocal.setSchema("single");
        initialIds = ids();
    }

    @AfterEach
    void deleteCreatedRecords() throws SQLException {
        HandlerContextThreadLocal.remove();

        List<Set<Integer>> createdIds = createdIds();
        List<RecordBO> recordBOs = List.of(biblioRecordBO, authoritiesRecordBO, vocabularyRecordBO);

        for (int i = 0; i < recordBOs.size(); i++) {
            RecordBO recordBO = recordBOs.get(i);
            createdIds.get(i).forEach(id -> recordBO.delete(recordBO.get(id)));
        }
    }

    static Stream<Arguments> recordsOfEachCatalog() {
        return Stream.of(
                Arguments.of(RecordType.BIBLIO, BOOK, List.of(1, 0, 0)),
                Arguments.of(RecordType.AUTHORITIES, AUTHORITY, List.of(0, 1, 0)),
                Arguments.of(RecordType.VOCABULARY, TERM, List.of(0, 0, 1)));
    }

    @ParameterizedTest
    @MethodSource("recordsOfEachCatalog")
    void recordsAreImportedWithThePermissionOfTheirCatalog(
            RecordType catalog, String marc, List<Integer> expected) throws SQLException {
        JSONObject result = importRecords(employee(catalog), entry(catalog, marc));

        assertEquals(1, result.getJSONArray("saved").length());
        assertEquals(expected, created());
    }

    @ParameterizedTest
    @MethodSource("recordsOfEachCatalog")
    void recordsAreNotImportedWithThePermissionsOfTheOtherCatalogs(
            RecordType catalog, String marc, List<Integer> ignored) throws SQLException {
        RecordType[] others =
                CATALOGS.stream().filter(other -> other != catalog).toArray(RecordType[]::new);

        assertThrows(
                AuthorizationException.class,
                () -> importRecords(employee(others), entry(catalog, marc)));

        assertEquals(List.of(0, 0, 0), created());
    }

    /** The first record alone could be imported. */
    @Test
    void nothingIsImportedWhenOneOfTheRecordsIsNotAllowed() throws SQLException {
        assertThrows(
                AuthorizationException.class,
                () ->
                        importRecords(
                                employee(RecordType.AUTHORITIES),
                                entry(RecordType.AUTHORITIES, AUTHORITY),
                                entry(RecordType.BIBLIO, BOOK)));

        assertEquals(List.of(0, 0, 0), created());
    }

    @Test
    void aRecordOfAnotherCatalogThanTheChosenOneIsRefusedAndTheOthersImported()
            throws SQLException {
        JSONObject result =
                importRecords(
                        employee(RecordType.AUTHORITIES),
                        entry(RecordType.AUTHORITIES, BOOK),
                        entry(RecordType.AUTHORITIES, AUTHORITY));

        assertEquals("[1]", result.getJSONArray("failed").toString());
        assertEquals("[2]", result.getJSONArray("saved").toString());
        assertEquals(List.of(0, 1, 0), created());
    }

    @ParameterizedTest
    @EnumSource(
            value = RecordType.class,
            names = {"BIBLIO", "HOLDING"})
    void holdingsAreNotImported(RecordType chosen) throws SQLException {
        JSONObject result = importRecords(employee(RecordType.BIBLIO), entry(chosen, HOLDING));

        assertEquals("[1]", result.getJSONArray("failed").toString());
        assertEquals(ActionResult.WARNING, HandlerContextThreadLocal.get().getMessage().getLevel());
        assertEquals(List.of(0, 0, 0), created());
    }

    /** As the import screen does, with the catalog the upload answered for each record. */
    @ParameterizedTest
    @ValueSource(strings = {"biblivre-import.mrc", "biblioteca-de-espanha.xml"})
    void uploadedFilesAreImportedWhole(String file) {
        Path path = Path.of("src/test/resources/cataloguing/import", file);
        List<Entry> entries =
                importBO.loadFromFile(() -> Files.newInputStream(path)).getRecordList().stream()
                        .map(dto -> entry(dto.getRecordType(), dto.getHumanReadableMarc()))
                        .toList();

        JSONObject result =
                importRecords(
                        employee(CATALOGS.toArray(RecordType[]::new)),
                        entries.toArray(Entry[]::new));

        assertEquals(entries.size(), result.getJSONArray("saved").length());
    }

    private record Entry(RecordType catalog, String marc) {}

    private static Entry entry(RecordType catalog, String marc) {
        return new Entry(catalog, marc);
    }

    private JSONObject importRecords(AuthorizationPoints points, Entry... entries) {
        ExtendedRequest request = mock(ExtendedRequest.class);
        when(request.getInteger("start", 1)).thenReturn(1);
        when(request.getInteger(eq("end"), anyInt())).thenReturn(entries.length);
        when(request.getLoggedUserId()).thenReturn(1);
        when(request.getAuthorizationPoints()).thenReturn(points);

        for (int i = 1; i <= entries.length; i++) {
            Entry entry = entries[i - 1];
            when(request.getString("marc_" + i)).thenReturn(entry.marc());
            when(request.getEnum(RecordType.class, "record_type_" + i)).thenReturn(entry.catalog());
        }

        HandlerContext context = new HandlerContext();
        HandlerContextThreadLocal.setHandlerContext(context);
        handler.saveImport(request, mock(ExtendedResponse.class));

        JSONObject json = context.getJson();
        Stream.of("saved", "failed")
                .filter(key -> !json.has(key))
                .forEach(key -> json.put(key, new JSONArray()));

        return json;
    }

    /** How many records each catalog gained. */
    private List<Integer> created() throws SQLException {
        return createdIds().stream().map(Set::size).toList();
    }

    private List<Set<Integer>> createdIds() throws SQLException {
        List<Set<Integer>> createdIds = ids();

        for (int i = 0; i < createdIds.size(); i++) {
            createdIds.get(i).removeAll(initialIds.get(i));
        }

        return createdIds;
    }

    private List<Set<Integer>> ids() throws SQLException {
        List<Set<Integer>> ids = new ArrayList<>();

        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            for (RecordType catalog : CATALOGS) {
                Set<Integer> catalogIds = new HashSet<>();

                try (ResultSet result =
                        statement.executeQuery("SELECT id FROM " + catalog + "_records")) {
                    while (result.next()) {
                        catalogIds.add(result.getInt(1));
                    }
                }

                ids.add(catalogIds);
            }
        }

        return ids;
    }

    private static AuthorizationPoints employee(RecordType... catalogs) {
        return new AuthorizationPoints(
                "single", true, true, Stream.of(catalogs).map(PERMISSIONS::get).toList());
    }

    private static String marc(String leader) {
        return """
        000 %s
        100 1 |aImportado
        150   |aImportado
        245 10|aImportado
        """
                .formatted(leader);
    }
}
