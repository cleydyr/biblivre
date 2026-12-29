package biblivre.cataloging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import biblivre.cataloging.holding.HoldingBO;
import biblivre.cataloging.holding.HoldingDTO;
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
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.sql.DataSource;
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

/** Changes stored records, through the handlers, with a request that says what it likes. */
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
    @Autowired private DataSource dataSource;
    @Autowired private biblivre.cataloging.authorities.Handler authoritiesHandler;
    @Autowired private biblivre.cataloging.bibliographic.Handler biblioHandler;
    @Autowired private biblivre.cataloging.holding.Handler holdingHandler;

    private final List<Integer> createdRecordIds = new ArrayList<>();
    private boolean createdAuthority;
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
        createdRecordIds.add(recordId);
        storedTitle = title();
    }

    @AfterEach
    void deleteRecords() throws SQLException {
        if (createdAuthority) {
            execute("DELETE FROM authorities_records WHERE id = " + recordId);
        }

        for (int id : createdRecordIds) {
            holdingBO.list(id).forEach(holdingBO::delete);
            biblioRecordBO.delete(biblioRecordBO.get(id));
        }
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
    void anotherCatalogCannotWriteOverTheRecordWithTheSameId() throws SQLException {
        moveTo(RecordDatabase.PRIVATE);
        createAuthorityWithTheIdOfTheRecord();
        ExtendedRequest request = request(recordId, recordId, RecordDatabase.MAIN, CATALOGER);
        when(request.getEnum(eq(MaterialType.class), eq("material_type"), any()))
                .thenReturn(MaterialType.BOOK);

        ValidationException refusal =
                assertThrows(ValidationException.class, () -> save(authoritiesHandler, request));

        assertEquals("error.invalid_parameters", refusal.getMessage());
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

    /** Rows from before holdings took the database of their record may still say "main". */
    @ParameterizedTest
    @EnumSource(
            value = RecordDatabase.class,
            names = {"MAIN", "PRIVATE"})
    void aHoldingOfAPrivateRecordCannotBeOverwrittenOrTakenAway(RecordDatabase stored)
            throws SQLException {
        int publicRecordId = createPublicRecord();
        moveTo(RecordDatabase.PRIVATE);
        HoldingDTO holding = createHolding(recordId);
        execute(
                "UPDATE biblio_holdings SET database = '%s' WHERE id = %d"
                        .formatted(stored, holding.getId()));

        assertDenied(holding.getId(), recordId);
        assertDenied(holding.getId(), publicRecordId);

        HoldingDTO after = (HoldingDTO) holdingBO.get(holding.getId());
        assertEquals(recordId, after.getRecordId());
        assertEquals(holding.getHumanReadableMarc(), after.getHumanReadableMarc());
    }

    @Test
    void aHoldingCannotBePutInAPrivateRecordWithoutThePermission() {
        int publicRecordId = createPublicRecord();
        HoldingDTO holding = createHolding(publicRecordId);
        moveTo(RecordDatabase.PRIVATE);

        assertDenied(0, recordId);
        assertDenied(holding.getId(), recordId);

        assertEquals(0, holdingBO.count(recordId));
        assertEquals(1, holdingBO.count(publicRecordId));
    }

    /** The holding form does not send a database. */
    @Test
    void aNewHoldingIsInTheDatabaseOfItsRecord() {
        moveTo(RecordDatabase.PRIVATE);

        assertEquals(RecordDatabase.PRIVATE, createHolding(recordId).getRecordDatabase());
    }

    /** Otherwise those who may open the holding in its new record could not edit or delete it. */
    @Test
    void aHoldingMovedToAPublicRecordLeavesThePrivateDatabase() {
        int publicRecordId = createPublicRecord();
        moveTo(RecordDatabase.PRIVATE);
        int holdingId = createHolding(recordId).getId();

        save(holdingHandler, request(holdingId, publicRecordId, null, PRIVATE_CATALOGER));

        HoldingDTO moved = (HoldingDTO) holdingBO.get(holdingId);
        assertEquals(publicRecordId, moved.getRecordId());
        assertEquals(RecordDatabase.MAIN, moved.getRecordDatabase());

        HandlerContext context =
                save(holdingHandler, request(holdingId, publicRecordId, null, CATALOGER));
        assertEquals(ActionResult.SUCCESS, context.getMessage().getLevel());

        deleteHolding(moved, employee("CATALOGING_BIBLIOGRAPHIC_DELETE"));
        assertEquals(0, holdingBO.count(publicRecordId));
    }

    @Test
    void aHoldingMovedToAPrivateRecordJoinsThePrivateDatabase() {
        int holdingId = createHolding(createPublicRecord()).getId();
        moveTo(RecordDatabase.PRIVATE);

        save(holdingHandler, request(holdingId, recordId, null, PRIVATE_CATALOGER));

        assertEquals(RecordDatabase.PRIVATE, holdingBO.get(holdingId).getRecordDatabase());
    }

    @Test
    void holdingsOfAPublicRecordCanStillBeEdited() {
        HoldingDTO holding = createHolding(recordId);

        HandlerContext context =
                save(holdingHandler, request(holding.getId(), recordId, null, CATALOGER));

        assertEquals(ActionResult.SUCCESS, context.getMessage().getLevel());
    }

    @ParameterizedTest
    @EnumSource(
            value = RecordDatabase.class,
            names = {"MAIN", "PRIVATE"})
    void aHoldingOfAPrivateRecordCannotBeDeletedWithoutThePermission(RecordDatabase stored)
            throws SQLException {
        moveTo(RecordDatabase.PRIVATE);
        HoldingDTO holding = createHolding(recordId);
        execute(
                "UPDATE biblio_holdings SET database = '%s' WHERE id = %d"
                        .formatted(stored, holding.getId()));

        assertThrows(
                AuthorizationException.class,
                () -> deleteHolding(holding, employee("CATALOGING_BIBLIOGRAPHIC_DELETE")));

        assertEquals(1, holdingBO.count(recordId));
    }

    @Test
    void aHoldingOfAPrivateRecordCanBeDeletedWithThePermission() {
        moveTo(RecordDatabase.PRIVATE);

        deleteHolding(
                createHolding(recordId),
                employee(
                        "CATALOGING_BIBLIOGRAPHIC_DELETE",
                        "CATALOGING_BIBLIOGRAPHIC_PRIVATE_DATABASE_ACCESS"));

        assertEquals(0, holdingBO.count(recordId));
    }

    @ParameterizedTest
    @EnumSource(
            value = RecordDatabase.class,
            names = {"MAIN", "WORK", "TRASH"})
    void holdingsOfOtherRecordsCanStillBeDeleted(RecordDatabase database) {
        moveTo(database);

        deleteHolding(createHolding(recordId), employee("CATALOGING_BIBLIOGRAPHIC_DELETE"));

        assertEquals(0, holdingBO.count(recordId));
    }

    @Test
    void aHoldingNeedsARecordThatExists() {
        HandlerContext context = save(holdingHandler, request(0, 2_000_000_018, null, CATALOGER));

        assertEquals("cataloging.error.record_not_found", context.getMessage().getText());
    }

    private void assertDenied(int holdingId, int parentId) {
        assertThrows(
                AuthorizationException.class,
                () -> save(holdingHandler, request(holdingId, parentId, null, CATALOGER)));
    }

    private HoldingDTO createHolding(int parentId) {
        save(holdingHandler, request(0, parentId, null, PRIVATE_CATALOGER));

        return holdingBO.list(parentId).iterator().next();
    }

    private int createPublicRecord() {
        RecordDTO record =
                MarcUtils.getBiblioRecordDTOFromHumanReadableMarc(
                        RecordBOTest._1984_HUMAN_READABLE_MARC);
        biblioRecordBO.save(record);
        createdRecordIds.add(record.getId());

        return record.getId();
    }

    private void createAuthorityWithTheIdOfTheRecord() throws SQLException {
        if (authoritiesRecordBO.get(recordId) != null) {
            return;
        }

        execute(
                """
                INSERT INTO authorities_records (id, iso2709, material, database, created_by)
                SELECT id, iso2709, 'authorities', 'main', 0 FROM biblio_records WHERE id = %d
                """
                        .formatted(recordId));
        createdAuthority = true;
    }

    private void execute(String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private void deleteHolding(HoldingDTO holding, AuthorizationPoints authorizationPoints) {
        ExtendedRequest request = mock(ExtendedRequest.class);
        when(request.getInteger("id", null)).thenReturn(holding.getId());
        when(request.getAuthorizationPoints()).thenReturn(authorizationPoints);
        HandlerContextThreadLocal.setHandlerContext(new HandlerContext());

        try {
            holdingHandler.delete(request, mock(ExtendedResponse.class));
        } finally {
            HandlerContextThreadLocal.remove();
        }
    }

    private HandlerContext save(
            CatalogingHandler handler,
            int id,
            RecordDatabase database,
            AuthorizationPoints authorizationPoints) {
        return save(handler, request(id, recordId, database, authorizationPoints));
    }

    private static HandlerContext save(CatalogingHandler handler, ExtendedRequest request) {
        HandlerContext context = new HandlerContext();
        HandlerContextThreadLocal.setHandlerContext(context);

        try {
            handler.save(request, mock(ExtendedResponse.class));
        } finally {
            HandlerContextThreadLocal.remove();
        }

        return context;
    }

    private static ExtendedRequest request(
            int id,
            int parentId,
            RecordDatabase database,
            AuthorizationPoints authorizationPoints) {
        ExtendedRequest request = mock(ExtendedRequest.class);
        when(request.getInteger("id")).thenReturn(id);
        when(request.getInteger("record_id")).thenReturn(parentId);
        when(request.getString("data")).thenReturn(NEW_MARC);
        when(request.getEnum(RecordDatabase.class, "database")).thenReturn(database);
        when(request.getEnum(RecordConvertion.class, "from")).thenReturn(RecordConvertion.MARC);
        when(request.getEnum(HoldingAvailability.class, "availability"))
                .thenReturn(HoldingAvailability.AVAILABLE);
        when(request.getEnum(eq(MaterialType.class), eq("material_type"), any()))
                .thenAnswer(invocation -> invocation.getArgument(2));
        when(request.getLoggedUserId()).thenReturn(1);
        when(request.getAuthorizationPoints()).thenReturn(authorizationPoints);

        return request;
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
