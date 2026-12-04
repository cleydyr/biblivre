package biblivre.circulation.lending;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import biblivre.circulation.lending.persistence.LendingDAO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LendingBOReturnTest {

    private LendingBO lendingBO;
    private LendingDAO lendingDAO;
    private LendingFineBO lendingFineBO;

    @BeforeEach
    void setUp() {
        lendingDAO = mock(LendingDAO.class);
        lendingFineBO = mock(LendingFineBO.class);

        lendingBO = new LendingBO();
        lendingBO.setLendingDAO(lendingDAO);
        lendingBO.setLendingFineBO(lendingFineBO);
    }

    @Test
    void doReturn_recordsTheFine() {
        LendingDTO lending = lending();
        when(lendingDAO.doReturn(5)).thenReturn(true);

        assertTrue(lendingBO.doReturn(lending, 3.5f, true));

        verify(lendingFineBO).createFine(lending, 3.5f, true);
    }

    @Test
    void doReturn_whenAlreadyReturned_doesNotRecordTheFineAgain() {
        LendingDTO lending = lending();
        when(lendingDAO.doReturn(5)).thenReturn(false);

        assertFalse(lendingBO.doReturn(lending, 3.5f, true));

        verify(lendingFineBO, never()).createFine(any(), any(), anyBoolean());
    }

    @Test
    void doReturn_whenLendingIsMissing_fails() {
        assertFalse(lendingBO.doReturn(null, 0f, false));
    }

    private static LendingDTO lending() {
        LendingDTO lending = new LendingDTO();
        lending.setId(5);
        return lending;
    }
}
