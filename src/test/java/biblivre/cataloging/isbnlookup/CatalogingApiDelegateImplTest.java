package biblivre.cataloging.isbnlookup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import biblivre.cataloging.isbnlookup.IsbnLookupException.Reason;
import biblivre.core.auth.LoggedUserAuthorization;
import biblivre.reports.generated.api.model.RestIsbnLookupEnabled;
import biblivre.reports.generated.api.model.RestIsbnLookupResult;
import biblivre.reports.generated.api.model.RestMarcDatafield;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class CatalogingApiDelegateImplTest {

    @Test
    void getIsbnLookupEnabled_reportsWhetherAProviderIsConfigured() {
        IsbnLookupService service = mock(IsbnLookupService.class);
        LoggedUserAuthorization authorization = mock(LoggedUserAuthorization.class);
        when(authorization.isAllowed("cataloging.bibliographic", "save")).thenReturn(true);
        when(service.isEnabled()).thenReturn(true);

        ResponseEntity<RestIsbnLookupEnabled> response =
                new CatalogingApiDelegateImpl(service, authorization).getIsbnLookupEnabled();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertTrue(response.getBody().getEnabled());
    }

    @Test
    void getIsbnLookupEnabled_forbidsUsersWhoCannotCatalogue() {
        IsbnLookupService service = mock(IsbnLookupService.class);
        LoggedUserAuthorization authorization = mock(LoggedUserAuthorization.class);

        ResponseEntity<RestIsbnLookupEnabled> response =
                new CatalogingApiDelegateImpl(service, authorization).getIsbnLookupEnabled();

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
    }

    @Test
    void statusFor_mapsEveryReason() {
        assertEquals(
                HttpStatus.BAD_REQUEST, CatalogingApiDelegateImpl.statusFor(Reason.INVALID_ISBN));
        assertEquals(HttpStatus.NOT_FOUND, CatalogingApiDelegateImpl.statusFor(Reason.NOT_FOUND));
        assertEquals(
                HttpStatus.SERVICE_UNAVAILABLE,
                CatalogingApiDelegateImpl.statusFor(Reason.DISABLED));
        assertEquals(
                HttpStatus.SERVICE_UNAVAILABLE,
                CatalogingApiDelegateImpl.statusFor(Reason.UPSTREAM_ERROR));
        assertEquals(
                HttpStatus.SERVICE_UNAVAILABLE,
                CatalogingApiDelegateImpl.statusFor(Reason.PROVIDER_REJECTED));
    }

    @Test
    void toRest_exposesDatafieldsAndHumanReadableMarc() {
        BookMetadata book =
                new BookMetadata(
                        "9788535914849",
                        "1984",
                        "",
                        "",
                        List.of("George Orwell"),
                        "",
                        "",
                        "Companhia das Letras",
                        "2009",
                        null,
                        "",
                        "",
                        List.of());

        RestIsbnLookupResult rest =
                CatalogingApiDelegateImpl.toRest(
                        new IsbnLookupResult(
                                "9788535914849",
                                "open-library",
                                BookMetadataMarcMapper.toRecord(book)));

        assertEquals("9788535914849", rest.getIsbn());
        assertEquals("open-library", rest.getProvider());
        assertEquals(
                List.of("020", "100", "245", "260"),
                rest.getDatafields().stream().map(RestMarcDatafield::getTag).toList());

        RestMarcDatafield title = rest.getDatafields().get(2);
        assertEquals("1", title.getInd1());
        assertEquals("0", title.getInd2());
        assertEquals("a", title.getSubfields().get(0).getCode());
        assertEquals("1984", title.getSubfields().get(0).getValue());

        RestMarcDatafield isbn = rest.getDatafields().get(0);
        assertEquals(" ", isbn.getInd1());

        assertTrue(rest.getMarc().contains("245 10"), rest.getMarc());
        assertTrue(rest.getMarc().contains("1984"), rest.getMarc());
    }
}
