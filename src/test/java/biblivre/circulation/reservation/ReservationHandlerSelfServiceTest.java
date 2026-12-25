package biblivre.circulation.reservation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import biblivre.administration.indexing.IndexingGroupBO;
import biblivre.cataloging.RecordBO;
import biblivre.cataloging.bibliographic.BiblioRecordBO;
import biblivre.cataloging.bibliographic.BiblioRecordDTO;
import biblivre.cataloging.enums.RecordType;
import biblivre.cataloging.search.SearchDTO;
import biblivre.circulation.user.UserBO;
import biblivre.circulation.user.UserDTO;
import biblivre.core.ExtendedRequest;
import biblivre.core.ExtendedResponse;
import biblivre.core.HandlerContext;
import biblivre.core.HandlerContextThreadLocal;
import biblivre.core.PagingDTO;
import biblivre.core.enums.ActionResult;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What readers can do with their own reservations. */
class ReservationHandlerSelfServiceTest {
    private static final int LOGIN_ID = 7;
    private static final int READER_ID = 42;
    private static final int RECORD_ID = 5;

    private final UserBO userBO = mock(UserBO.class);
    private final BiblioRecordBO biblioRecordBO = mock(BiblioRecordBO.class);
    private final ReservationBO reservationBO = mock(ReservationBO.class);
    private final IndexingGroupBO indexingGroupBO = mock(IndexingGroupBO.class);
    private final ExtendedRequest request = mock(ExtendedRequest.class);
    private final ExtendedResponse response = mock(ExtendedResponse.class);

    private final Handler handler = new Handler();
    private final UserDTO reader = new UserDTO();
    private final BiblioRecordDTO record = new BiblioRecordDTO();

    @BeforeEach
    void setUp() {
        HandlerContextThreadLocal.setHandlerContext(new HandlerContext());

        handler.setUserBO(userBO);
        handler.setBiblioRecordBO(biblioRecordBO);
        handler.setReservationBO(reservationBO);
        handler.setIndexingGroupBO(indexingGroupBO);

        reader.setId(READER_ID);
        record.setId(RECORD_ID);

        when(request.getLoggedUserId()).thenReturn(LOGIN_ID);
        when(request.getInteger("record_id")).thenReturn(RECORD_ID);
        when(userBO.getUserByLoginId(LOGIN_ID)).thenReturn(reader);
        when(biblioRecordBO.get(RECORD_ID, RecordBO.MARC_INFO)).thenReturn(record);
        when(biblioRecordBO.getRecordType()).thenReturn(RecordType.BIBLIO);
    }

    @AfterEach
    void tearDown() {
        HandlerContextThreadLocal.remove();
    }

    @Test
    void selfOpen_findsTheReaderFromTheSession() {
        when(reservationBO.getReservationBags(reader)).thenReturn(List.of());

        handler.selfOpen(request, response);

        assertEquals(READER_ID, handler.getJson().getJSONObject("data").getInt("id"));
    }

    @Test
    void selfOpen_warnsWhenTheLoginHasNoReader() {
        when(userBO.getUserByLoginId(LOGIN_ID)).thenReturn(null);

        handler.selfOpen(request, response);

        assertEquals(ActionResult.WARNING, handler.getMessage().getLevel());
        assertFalse(handler.getJson().getBoolean("has_reader"));
    }

    @Test
    void selfReserve_reservesForTheLoggedReader() {
        when(request.getInteger("user_id", null)).thenReturn(null);
        when(reservationBO.reserve(record, reader, LOGIN_ID)).thenReturn(99);
        when(reservationBO.get(99)).thenReturn(new ReservationDTO());

        handler.selfReserve(request, response);

        assertEquals(ActionResult.SUCCESS, handler.getMessage().getLevel());
        verify(reservationBO).reserve(record, reader, LOGIN_ID);
    }

    @Test
    void selfReserve_refusesTheIdOfAnotherReader() {
        when(request.getInteger("user_id", null)).thenReturn(READER_ID + 1);

        handler.selfReserve(request, response);

        assertEquals(ActionResult.WARNING, handler.getMessage().getLevel());
        verify(reservationBO, never()).reserve(any(), any(), anyInt());
    }

    @Test
    void selfReserve_warnsWhenTheLoginHasNoReader() {
        when(userBO.getUserByLoginId(LOGIN_ID)).thenReturn(null);

        handler.selfReserve(request, response);

        assertEquals(ActionResult.WARNING, handler.getMessage().getLevel());
        verify(reservationBO, never()).reserve(any(), any(), anyInt());
    }

    @Test
    void selfPaginate_doesNotTellWhoReservedTheRecords() {
        mockStoredSearch();

        handler.selfPaginate(request, response);

        assertTrue(handler.getJson().has("search"));
        verify(reservationBO, never()).populateReservationInfoByBiblio(any());
    }

    @Test
    void paginate_tellsStaffWhoReservedTheRecords() {
        mockStoredSearch();

        handler.paginate(request, response);

        assertTrue(handler.getJson().has("search"));
        verify(reservationBO).populateReservationInfoByBiblio(any());
    }

    private void mockStoredSearch() {
        SearchDTO search = new SearchDTO(RecordType.BIBLIO);
        search.setPaging(new PagingDTO(1, 20, 0));
        search.setIndexingGroupCount(Map.of());
        search.add(record);

        when(request.getInteger("search_id", null)).thenReturn(1);
        when(request.getInteger("sort", 0)).thenReturn(0);
        when(request.getInteger("page", 1)).thenReturn(2);
        when(request.getInteger("indexing_group", 0)).thenReturn(0);
        when(biblioRecordBO.getSearch(1)).thenReturn(search);
    }
}
