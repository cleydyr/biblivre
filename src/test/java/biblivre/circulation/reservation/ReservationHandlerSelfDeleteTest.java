package biblivre.circulation.reservation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import biblivre.AbstractContainerDatabaseTest;
import biblivre.TestDatasourceConfiguration;
import biblivre.core.ExtendedRequest;
import biblivre.core.ExtendedResponse;
import biblivre.core.HandlerContext;
import biblivre.core.HandlerContextThreadLocal;
import biblivre.core.SchemaThreadLocal;
import biblivre.core.enums.ActionResult;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDate;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Reservations hold a reader id (users.id), while the session holds a login id (logins.id). The two
 * sequences are independent, so the ids used here differ on purpose.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers
@Import({TestDatasourceConfiguration.class})
@ActiveProfiles("test")
class ReservationHandlerSelfDeleteTest extends AbstractContainerDatabaseTest {
    private static final int RECORD_ID = 880021;
    private static final int READER_ID = 880023;
    private static final int READER_LOGIN_ID = 880024;

    /** Another reader, whose reader id equals the first reader's login id. */
    private static final int OTHER_READER_ID = READER_LOGIN_ID;

    @Autowired DataSource dataSource;
    @Autowired Handler handler;
    @Autowired ReservationDAOImpl reservationDAO;

    @BeforeEach
    void setUp() throws Exception {
        SchemaThreadLocal.setSchema("single");
        HandlerContextThreadLocal.setHandlerContext(new HandlerContext());

        execute(
                "INSERT INTO biblio_records (id, iso2709) VALUES (%d, '')".formatted(RECORD_ID),
                "INSERT INTO logins (id, login, employee) VALUES (%d, 'self-delete', false)"
                        .formatted(READER_LOGIN_ID),
                "INSERT INTO users (id, name, type, status, login_id) VALUES (%d, 'Reader', 1, 'active', %d)"
                        .formatted(READER_ID, READER_LOGIN_ID),
                "INSERT INTO users (id, name, type, status) VALUES (%d, 'Other', 1, 'active')"
                        .formatted(OTHER_READER_ID));
    }

    @AfterEach
    void tearDown() throws Exception {
        HandlerContextThreadLocal.remove();

        // reservations are removed by ON DELETE CASCADE on the record
        execute(
                "DELETE FROM users WHERE id IN (%d, %d)".formatted(READER_ID, OTHER_READER_ID),
                "DELETE FROM logins WHERE id = %d".formatted(READER_LOGIN_ID),
                "DELETE FROM biblio_records WHERE id = %d".formatted(RECORD_ID));
    }

    @Test
    void readersCancelTheirOwnReservation() {
        int reservationId = reserveFor(READER_ID);

        handler.selfDelete(requestToCancel(reservationId), mock(ExtendedResponse.class));

        assertNull(reservationDAO.get(reservationId));
        assertEquals(ActionResult.SUCCESS, handler.getMessage().getLevel());
    }

    @Test
    void readersCannotCancelTheReservationOfAnotherReader() {
        int reservationId = reserveFor(OTHER_READER_ID);

        handler.selfDelete(requestToCancel(reservationId), mock(ExtendedResponse.class));

        assertNotNull(reservationDAO.get(reservationId));
        assertEquals(ActionResult.WARNING, handler.getMessage().getLevel());
    }

    private int reserveFor(int readerId) {
        ReservationDTO reservation = new ReservationDTO();
        reservation.setRecordId(RECORD_ID);
        reservation.setUserId(readerId);
        reservation.setExpires(LocalDate.now().plusDays(5));

        return reservationDAO.insert(reservation);
    }

    private static ExtendedRequest requestToCancel(int reservationId) {
        ExtendedRequest request = mock(ExtendedRequest.class);
        when(request.getInteger("id")).thenReturn(reservationId);
        when(request.getLoggedUserId()).thenReturn(READER_LOGIN_ID);

        return request;
    }

    private void execute(String... statements) throws Exception {
        try (Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()) {
            for (String sql : statements) {
                statement.execute(sql);
            }
        }
    }
}
