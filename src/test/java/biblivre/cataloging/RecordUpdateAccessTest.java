package biblivre.cataloging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import biblivre.AbstractContainerDatabaseTest;
import biblivre.TestDatasourceConfiguration;
import biblivre.cataloging.authorities.AuthoritiesRecordBO;
import biblivre.cataloging.bibliographic.BiblioRecordBO;
import biblivre.cataloging.bibliographic.BiblioRecordDTO;
import biblivre.cataloging.enums.HoldingAvailability;
import biblivre.cataloging.enums.RecordDatabase;
import biblivre.cataloging.holding.AutomaticHoldingDTO;
import biblivre.cataloging.holding.HoldingBO;
import biblivre.core.ExtendedRequest;
import biblivre.core.ExtendedResponse;
import biblivre.core.HandlerContext;
import biblivre.core.HandlerContextThreadLocal;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.auth.AuthorizationPoints;
import biblivre.core.enums.ActionResult;
import biblivre.core.exceptions.AuthorizationException;
import biblivre.core.exceptions.ValidationException;
import biblivre.marc.MaterialType;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;
import utils.MarcUtils;

/** Saves over stored records, through the handlers, with a request that says what it likes. */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Import({TestDatasourceConfiguration.class})
@ActiveProfiles("test")
class RecordUpdateAccessTest extends AbstractContainerDatabaseTest {
    private static final String NEW_TITLE = "Titulo trocado";
    private static final String NEW_MARC =
            """
            000 01258nam a2200217 a 4500
            245 10|a%s
            """
                    .formatted(NEW_TITLE);

    private static final AuthorizationPoints CATALOGER =
            employee("CATALOGING_BIBLIOGRAPHIC_SAVE", "CATALOGING_AUTHORITIES_SAVE");

    private static final AuthorizationPoints PRIVATE_CATALOGER =
            employee(
                    "CATALOGING_BIBLIOGRAPHIC_SAVE",
                    "CATALOGING_BIBLIOGRAPHIC_PRIVATE_DATABASE_ACCESS");

    @Autowired private BiblioRecordBO biblioRecordBO;
    @Autowired private AuthoritiesRecordBO authoritiesRecordBO;
    @Autowired private HoldingBO holdingBO;
    @Autowired private biblivre.cataloging.bibliographic.Handler biblioHandler;
    @Autowired private biblivre.cataloging.holding.Handler holdingHandler;

    private int recordId;
    private String storedTitle;

    @BeforeEach
    void createRecord() {
        SchemaThreadLocal.setSchema("single");

        RecordDTO record =
                MarcUtils.getBiblioRecordDTOFromHumanReadableMarc(
                        RecordBOTest._1822_HUMAN_READABLE_MARC);
        biblioRecordBO.save(record);
        recordId = record.getId();
        storedTitle = title();
    }

    @AfterEach
    void deleteRecord() {
        holdingBO.list(recordId).forEach(holdingBO::delete);
        biblioRecordBO.delete(biblioRecordBO.get(recordId));
    }

    /** With no database in the request, a record counts as being in the main one. */
    @ParameterizedTest
    @NullSource
    @EnumSource(RecordDatabase.class)
    void aPrivateRecordCannotBeOverwrittenWhateverTheRequestSays(RecordDatabase requested) {
        moveTo(RecordDatabase.PRIVATE);

        assertThrows(
                AuthorizationException.class,
                () -> save(biblioHandler, recordId, requested, CATALOGER));

        assertEquals(storedTitle, title());
    }

    @Test
    void aPrivateRecordCanBeEditedWithThePermissionAndStaysPrivate() {
        moveTo(RecordDatabase.PRIVATE);

        HandlerContext context =
                save(biblioHandler, recordId, RecordDatabase.MAIN, PRIVATE_CATALOGER);

        assertEquals(ActionResult.SUCCESS, context.getMessage().getLevel());
        assertEquals(NEW_TITLE, title());
        assertEquals(RecordDatabase.PRIVATE, biblioRecordBO.get(recordId).getRecordDatabase());
        assertEquals(
                RecordDatabase.PRIVATE, context.getJson().getJSONObject("data").get("database"));
    }

    @ParameterizedTest
    @EnumSource(
            value = RecordDatabase.class,
            names = {"MAIN", "WORK", "TRASH"})
    void otherRecordsCanStillBeEdited(RecordDatabase database) {
        moveTo(database);

        save(biblioHandler, recordId, database, CATALOGER);

        assertEquals(NEW_TITLE, title());
        assertEquals(database, biblioRecordBO.get(recordId).getRecordDatabase());
    }

    /** The material type picks the table, so this one would be written over the biblio record. */
    @Test
    void anotherCatalogCannotWriteOverTheRecordWithTheSameId() {
        moveTo(RecordDatabase.PRIVATE);
        RecordDTO forged =
                MarcUtils.getBiblioRecordDTOFromHumanReadableMarc(
                        RecordBOTest._1984_HUMAN_READABLE_MARC);
        forged.setMaterialType(MaterialType.BOOK);
        forged.setNew(false);
        forged.setId(recordId);

        assertThrows(
                ValidationException.class,
                () -> authoritiesRecordBO.saveOrUpdate(forged, 1, CATALOGER));

        assertEquals(storedTitle, title());
    }

    @Test
    void aRecordThatIsNotStoredCannotBeUpdated() {
        RecordDTO unknown =
                MarcUtils.getBiblioRecordDTOFromHumanReadableMarc(
                        RecordBOTest._1822_HUMAN_READABLE_MARC);
        unknown.setNew(false);
        unknown.setId(2_000_000_018);

        assertThrows(
                ValidationException.class,
                () -> biblioRecordBO.saveOrUpdate(unknown, 1, CATALOGER));
    }

    @Test
    void creatingAPrivateRecordStillNeedsThePermission() {
        assertThrows(
                AuthorizationException.class,
                () -> save(biblioHandler, 0, RecordDatabase.PRIVATE, CATALOGER));
    }

    @Test
    void aPrivateHoldingCannotBeOverwrittenAsAPublicOne() {
        AutomaticHoldingDTO holdings = new AutomaticHoldingDTO();
        holdings.setBiblioRecordDto(biblioRecordBO.get(recordId));
        holdings.setHoldingCount(1);
        holdings.setNumberOfIssues(1);
        holdings.setIssueNumber(0);
        holdings.setDatabase(RecordDatabase.MAIN);
        holdings.setCreatedBy(0);
        assertTrue(holdingBO.createAutomaticHolding(holdings));
        moveTo(RecordDatabase.PRIVATE);
        int holdingId = holdingBO.list(recordId).iterator().next().getId();
        String stored = holdingBO.get(holdingId).getHumanReadableMarc();

        assertThrows(
                AuthorizationException.class,
                () -> save(holdingHandler, holdingId, RecordDatabase.MAIN, CATALOGER));

        assertEquals(stored, holdingBO.get(holdingId).getHumanReadableMarc());
    }

    private HandlerContext save(
            CatalogingHandler handler,
            int id,
            RecordDatabase database,
            AuthorizationPoints authorizationPoints) {
        ExtendedRequest request = mock(ExtendedRequest.class);
        when(request.getInteger("id")).thenReturn(id);
        when(request.getInteger("record_id")).thenReturn(recordId);
        when(request.getString("data")).thenReturn(NEW_MARC);
        when(request.getEnum(RecordDatabase.class, "database")).thenReturn(database);
        when(request.getEnum(RecordConvertion.class, "from")).thenReturn(RecordConvertion.MARC);
        when(request.getEnum(HoldingAvailability.class, "availability"))
                .thenReturn(HoldingAvailability.AVAILABLE);
        when(request.getEnum(eq(MaterialType.class), eq("material_type"), any()))
                .thenAnswer(invocation -> invocation.getArgument(2));
        when(request.getLoggedUserId()).thenReturn(1);
        when(request.getAuthorizationPoints()).thenReturn(authorizationPoints);

        HandlerContext context = new HandlerContext();
        HandlerContextThreadLocal.setHandlerContext(context);

        try {
            handler.save(request, mock(ExtendedResponse.class));
        } finally {
            HandlerContextThreadLocal.remove();
        }

        return context;
    }

    private String title() {
        return ((BiblioRecordDTO) biblioRecordBO.get(recordId)).getTitle();
    }

    private void moveTo(RecordDatabase database) {
        AuthorizationPoints administrator = employee();
        administrator.setAdmin(true);

        biblioRecordBO.moveRecords(Set.of(recordId), database, 0, administrator);
    }

    private static AuthorizationPoints employee(String... permissions) {
        return new AuthorizationPoints("single", true, true, List.of(permissions));
    }
}
