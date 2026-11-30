package biblivre.cataloging.search.intelligent;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class IntelligentSearchServiceImplTest {

    private IntelligentSearchProperties properties;
    private IntelligentSearchDAO dao;
    private IntelligentSearchServiceImpl service;

    @BeforeEach
    void setUp() {
        properties = new IntelligentSearchProperties();
        dao = mock(IntelligentSearchDAO.class);
        service =
                new IntelligentSearchServiceImpl(
                        properties,
                        mock(EmbeddingProvider.class),
                        new BibliographicSearchTextBuilder(),
                        dao);
    }

    @Test
    void clearAllDoesNotTouchSearchTableWhenDisabled() {
        properties.setEnabled(false);

        service.clearAll();

        verifyNoInteractions(dao);
    }

    @Test
    void deleteRecordDoesNotTouchSearchTableWhenDisabled() {
        properties.setEnabled(false);

        service.deleteRecord(42);

        verifyNoInteractions(dao);
    }

    @Test
    void clearAllDelegatesWhenEnabled() {
        properties.setEnabled(true);

        service.clearAll();

        verify(dao).clearAll();
    }

    @Test
    void deleteRecordDelegatesWhenEnabled() {
        properties.setEnabled(true);

        service.deleteRecord(42);

        verify(dao).delete(42);
    }
}
