package biblivre.cataloging;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import biblivre.AbstractContainerDatabaseTest;
import biblivre.TestDatasourceConfiguration;
import biblivre.cataloging.authorities.AuthoritiesRecordBO;
import biblivre.cataloging.bibliographic.BiblioRecordBO;
import biblivre.cataloging.bibliographic.PaginableRecordBO;
import biblivre.cataloging.enums.RecordDatabase;
import biblivre.cataloging.search.SearchDTO;
import biblivre.cataloging.search.SearchQueryDTO;
import biblivre.cataloging.vocabulary.VocabularyRecordBO;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.auth.AuthorizationPointTypes;
import biblivre.core.auth.AuthorizationPoints;
import biblivre.core.exceptions.AuthorizationException;
import biblivre.core.file.DiskFile;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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

    private static void assertDenied(Executable executable) {
        assertThrows(AuthorizationException.class, executable);
    }

    private static SearchDTO search(PaginableRecordBO recordBO, AuthorizationPoints points) {
        return recordBO.search(new SearchQueryDTO(LIST_TRASH), points);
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
