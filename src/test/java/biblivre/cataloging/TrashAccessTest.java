package biblivre.cataloging;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import biblivre.AbstractContainerDatabaseTest;
import biblivre.TestDatasourceConfiguration;
import biblivre.cataloging.authorities.AuthoritiesRecordBO;
import biblivre.cataloging.bibliographic.BiblioRecordBO;
import biblivre.cataloging.bibliographic.PaginableRecordBO;
import biblivre.cataloging.enums.RecordDatabase;
import biblivre.cataloging.holding.AutomaticHoldingDTO;
import biblivre.cataloging.holding.Handler;
import biblivre.cataloging.holding.HoldingBO;
import biblivre.cataloging.holding.HoldingDTO;
import biblivre.cataloging.search.SearchDTO;
import biblivre.cataloging.search.SearchQueryDTO;
import biblivre.cataloging.vocabulary.VocabularyRecordBO;
import biblivre.core.ExtendedRequest;
import biblivre.core.ExtendedResponse;
import biblivre.core.HandlerContext;
import biblivre.core.HandlerContextThreadLocal;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.auth.AuthorizationPointTypes;
import biblivre.core.auth.AuthorizationPoints;
import biblivre.core.exceptions.AuthorizationException;
import biblivre.core.file.DiskFile;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;
import utils.MarcUtils;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Import({TestDatasourceConfiguration.class})
@ActiveProfiles("test")
class TrashAccessTest extends AbstractContainerDatabaseTest {
    private static final String LIST_TRASH =
            """
            {"database":"trash","material_type":"all","search_mode":"list_all"}
            """;

    @Autowired private BiblioRecordBO biblioRecordBO;
    @Autowired private AuthoritiesRecordBO authoritiesRecordBO;
    @Autowired private VocabularyRecordBO vocabularyRecordBO;
    @Autowired private HoldingBO holdingBO;
    @Autowired private Handler holdingHandler;

    private RecordDTO trashed;

    @BeforeEach
    void createTrashedRecord() {
        SchemaThreadLocal.setSchema("single");

        trashed =
                MarcUtils.getBiblioRecordDTOFromHumanReadableMarc(
                        RecordBOTest._1822_HUMAN_READABLE_MARC);
        trashed.setRecordDatabase(RecordDatabase.TRASH);
        biblioRecordBO.save(trashed);
    }

    @AfterEach
    void deleteTrashedRecord() {
        holdingBO.list(trashed.getId()).forEach(holdingBO::delete);
        biblioRecordBO.delete(trashed);
    }

    @Test
    void anonymousCannotSearchTheTrash() {
        assertDenied(() -> search(biblioRecordBO, null));
        assertDenied(() -> search(authoritiesRecordBO, null));
        assertDenied(() -> search(vocabularyRecordBO, null));
    }

    @Test
    void anonymousCannotPaginateASearchOfTheTrash() {
        SearchDTO search = search(biblioRecordBO, employee("CATALOGING_BIBLIOGRAPHIC_SAVE"));

        assertDenied(() -> biblioRecordBO.paginateSearch(search, null));
    }

    @Test
    void anonymousCannotCountTheTrash() {
        assertDenied(() -> biblioRecordBO.count(trashQuery(), null));
    }

    @Test
    void anonymousCannotOpenATrashedRecord() {
        assertDenied(() -> biblioRecordBO.open(trashed.getId(), null));
    }

    @Test
    void anonymousCannotExportATrashedRecord() {
        assertDenied(() -> biblioRecordBO.createExportFile(Set.of(trashed.getId()), null));
    }

    @Test
    void readersAndOtherEmployeesCannotSearchTheTrash() {
        assertDenied(
                () ->
                        search(
                                biblioRecordBO,
                                new AuthorizationPoints("single", true, false, List.of())));
        assertDenied(() -> search(biblioRecordBO, employee("CIRCULATION_LIST")));
        assertDenied(() -> search(biblioRecordBO, employee("CATALOGING_AUTHORITIES_SAVE")));
    }

    @ParameterizedTest
    @EnumSource(
            value = AuthorizationPointTypes.class,
            names = {
                "CATALOGING_BIBLIOGRAPHIC_SAVE",
                "CATALOGING_BIBLIOGRAPHIC_DELETE",
                "CATALOGING_BIBLIOGRAPHIC_MOVE",
                "CATALOGING_PRINT_LABELS"
            })
    void cataloguersKeepUsingTheTrash(AuthorizationPointTypes permission) throws Exception {
        AuthorizationPoints cataloguer = employee(permission.name());

        SearchDTO search = search(biblioRecordBO, cataloguer);

        assertEquals(List.of(trashed.getId()), search.stream().map(RecordDTO::getId).toList());
        assertDoesNotThrow(() -> biblioRecordBO.paginateSearch(search, cataloguer));
        assertEquals(1, biblioRecordBO.count(trashQuery(), cataloguer));
        assertNotNull(biblioRecordBO.open(trashed.getId(), cataloguer));

        try (DiskFile file = biblioRecordBO.createExportFile(Set.of(trashed.getId()), cataloguer)) {
            assertNotNull(file);
        }
    }

    @Test
    void eachCatalogHasItsOwnTrashPermission() {
        assertDoesNotThrow(
                () -> search(authoritiesRecordBO, employee("CATALOGING_AUTHORITIES_SAVE")));
        assertDoesNotThrow(
                () -> search(vocabularyRecordBO, employee("CATALOGING_VOCABULARY_SAVE")));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aSavedSearchStopsReturningRecordsMovedToTheTrash(boolean holdingSearch) {
        createHolding();
        moveTo(RecordDatabase.MAIN);

        SearchDTO search =
                biblioRecordBO.search(
                        new SearchQueryDTO(
                                """
                                {"database":"main","material_type":"all","search_mode":"simple",
                                 "holding_search":%s,"search_terms":[{"query":"sábio"}]}
                                """
                                        .formatted(holdingSearch)),
                        null);
        long matches = search.getPaging().getRecordCount();
        assertEquals(1, resultsOfTheTestRecord(search));
        assertEquals(holdingSearch, search.iterator().next() instanceof HoldingDTO);

        moveTo(RecordDatabase.TRASH);

        SearchDTO saved = biblioRecordBO.getSearch(search.getId());
        assertEquals(holdingSearch, saved.getQuery().isHoldingSearch());
        saved.setSort(search.getSort());
        saved.getPaging().setPage(1);
        biblioRecordBO.paginateSearch(saved, null);

        assertEquals(0, resultsOfTheTestRecord(saved));
        assertEquals(matches - 1, saved.getPaging().getRecordCount());
    }

    @ParameterizedTest
    @EnumSource(
            value = RecordDatabase.class,
            names = {"TRASH", "PRIVATE"})
    void anonymousCannotReadHoldingsOfARestrictedRecord(RecordDatabase database) {
        HoldingDTO holding = createHolding();
        moveTo(database);

        assertDenied(() -> openHolding(holding, null));
        assertDenied(() -> listHoldings(null));
    }

    @Test
    void holdingSearchesNeedThePermissionsOfBothCatalogs() {
        String query = LIST_TRASH.replace("}", ",\"holding_search\":true}");
        AuthorizationPoints authorities = employee("CATALOGING_AUTHORITIES_SAVE");
        AuthorizationPoints vocabulary = employee("CATALOGING_VOCABULARY_SAVE");
        AuthorizationPoints bibliographic = employee("CATALOGING_BIBLIOGRAPHIC_SAVE");

        assertDenied(() -> authoritiesRecordBO.search(new SearchQueryDTO(query), authorities));
        assertDenied(() -> vocabularyRecordBO.search(new SearchQueryDTO(query), vocabulary));
        assertDenied(() -> authoritiesRecordBO.search(new SearchQueryDTO(query), bibliographic));
        assertDenied(() -> vocabularyRecordBO.search(new SearchQueryDTO(query), bibliographic));
        assertDenied(() -> authoritiesRecordBO.paginateSearch(savedSearch(query), authorities));
        assertDenied(() -> vocabularyRecordBO.paginateSearch(savedSearch(query), vocabulary));

        assertDoesNotThrow(() -> biblioRecordBO.search(new SearchQueryDTO(query), bibliographic));
    }

    @Test
    void holdingsOfPublicRecordsStayPublicAndCataloguersReadTrashedOnes() {
        HoldingDTO holding = createHolding();
        AuthorizationPoints cataloguer = employee("CATALOGING_BIBLIOGRAPHIC_SAVE");

        assertNotNull(openHolding(holding, cataloguer).opt("data"));
        assertNotNull(listHoldings(cataloguer).opt("list"));

        moveTo(RecordDatabase.MAIN);

        assertNotNull(openHolding(holding, null).opt("data"));
        assertNotNull(listHoldings(null).opt("list"));
    }

    @Test
    void mainAndWorkDatabasesStayPublic() {
        Stream.of("main", "work")
                .map(database -> LIST_TRASH.replace("trash", database))
                .forEach(
                        query ->
                                assertDoesNotThrow(
                                        () ->
                                                biblioRecordBO.search(
                                                        new SearchQueryDTO(query), null)));
    }

    /** Other test classes share the database, so a search may also match their records. */
    private long resultsOfTheTestRecord(SearchDTO search) {
        int recordId = trashed.getId();

        return search.stream()
                .mapToInt(
                        result -> result instanceof HoldingDTO h ? h.getRecordId() : result.getId())
                .filter(id -> id == recordId)
                .count();
    }

    private void moveTo(RecordDatabase database) {
        AuthorizationPoints administrator = employee("CATALOGING_BIBLIOGRAPHIC_MOVE");
        administrator.setAdmin(true);

        biblioRecordBO.moveRecords(Set.of(trashed.getId()), database, 0, administrator);
    }

    private HoldingDTO createHolding() {
        AutomaticHoldingDTO holdings = new AutomaticHoldingDTO();
        holdings.setBiblioRecordDto(trashed);
        holdings.setHoldingCount(1);
        holdings.setNumberOfIssues(1);
        holdings.setIssueNumber(0);
        holdings.setDatabase(RecordDatabase.TRASH);
        holdings.setCreatedBy(0);
        holdingBO.createAutomaticHolding(holdings);

        return holdingBO.list(trashed.getId()).iterator().next();
    }

    private JSONObject openHolding(HoldingDTO holding, AuthorizationPoints points) {
        return callHoldingHandler("id", holding.getId(), points, holdingHandler::open);
    }

    private JSONObject listHoldings(AuthorizationPoints points) {
        return callHoldingHandler("record_id", trashed.getId(), points, holdingHandler::list);
    }

    private static JSONObject callHoldingHandler(
            String parameter,
            int id,
            AuthorizationPoints points,
            BiConsumer<ExtendedRequest, ExtendedResponse> action) {
        HandlerContext handlerContext = new HandlerContext();
        HandlerContextThreadLocal.setHandlerContext(handlerContext);

        ExtendedRequest request = mock(ExtendedRequest.class);
        when(request.getInteger(parameter)).thenReturn(id);
        when(request.getInteger(parameter, null)).thenReturn(id);
        when(request.getAuthorizationPoints()).thenReturn(points);

        try {
            action.accept(request, mock(ExtendedResponse.class));
        } finally {
            HandlerContextThreadLocal.remove();
        }

        return handlerContext.getJson();
    }

    private static void assertDenied(Executable executable) {
        assertThrows(AuthorizationException.class, executable);
    }

    private static SearchDTO search(PaginableRecordBO recordBO, AuthorizationPoints points) {
        return recordBO.search(new SearchQueryDTO(LIST_TRASH), points);
    }

    private SearchDTO savedSearch(String query) {
        SearchDTO search = new SearchDTO(biblioRecordBO.getRecordType());
        search.setQuery(new SearchQueryDTO(query));
        return search;
    }

    private SearchDTO trashQuery() {
        SearchDTO search = new SearchDTO(biblioRecordBO.getRecordType());
        search.setQuery(new SearchQueryDTO(RecordDatabase.TRASH));
        return search;
    }

    private static AuthorizationPoints employee(String permission) {
        return new AuthorizationPoints("single", true, true, List.of(permission));
    }
}
