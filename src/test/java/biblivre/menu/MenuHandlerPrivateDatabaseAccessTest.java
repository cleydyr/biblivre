package biblivre.menu;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import biblivre.administration.indexing.IndexingGroupBO;
import biblivre.core.ExtendedRequest;
import biblivre.core.ExtendedResponse;
import biblivre.core.auth.AuthorizationPoints;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MenuHandlerPrivateDatabaseAccessTest {

    private final Handler handler = new Handler();
    private final ExtendedRequest request = mock(ExtendedRequest.class);
    private final ExtendedResponse response = mock(ExtendedResponse.class);

    @BeforeEach
    void setUp() {
        handler.setIndexingGroupBO(mock(IndexingGroupBO.class));
    }

    @Test
    void catalogingPageOffersPrivateDatabaseWhenUserMayAccessIt() {
        AuthorizationPoints authorizationPoints = mock(AuthorizationPoints.class);
        when(authorizationPoints.isAllowed("cataloging.bibliographic", "private_database_access"))
                .thenReturn(true);
        when(request.getAuthorizationPoints()).thenReturn(authorizationPoints);

        handler.catalogingLabels(request, response);

        verify(request).setAttribute("privateDatabaseAccess", true);
    }

    @Test
    void catalogingPageHidesPrivateDatabaseWhenUserMayNotAccessIt() {
        when(request.getAuthorizationPoints()).thenReturn(mock(AuthorizationPoints.class));

        handler.catalogingLabels(request, response);

        verify(request).setAttribute("privateDatabaseAccess", false);
    }

    @Test
    void catalogingPageHidesPrivateDatabaseWithoutLoggedUser() {
        handler.catalogingLabels(request, response);

        verify(request).setAttribute("privateDatabaseAccess", false);
    }
}
