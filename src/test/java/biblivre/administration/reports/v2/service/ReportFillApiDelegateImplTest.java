package biblivre.administration.reports.v2.service;

import static biblivre.administration.reports.v2.service.ReportApiDelegateImplTest.allowing;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import biblivre.administration.reports.v2.exception.ReportException;
import biblivre.administration.reports.v2.model.Report;
import biblivre.administration.reports.v2.model.ReportFill;
import biblivre.reports.generated.api.model.RestReportFill;
import biblivre.reports.generated.api.model.RestReportFillRequest;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

class ReportFillApiDelegateImplTest {

    private static RestReportFillRequest request() {
        RestReportFillRequest request = new RestReportFillRequest();
        request.setReportTemplateId(42L);
        request.setParameters(Map.of("dataInicio", "2024-01-01"));
        return request;
    }

    private static ReportFillApiDelegateImpl delegate(
            ReportFillService reportFillService, boolean allowed) {
        ReportFillApiDelegateImpl delegate = new ReportFillApiDelegateImpl();
        delegate.setReportService(reportFillService);
        delegate.setReportAccessGuard(allowing(allowed));
        return delegate;
    }

    @Test
    void createReportFill_pointsToTheAuthorizedDownload() throws Exception {
        Report report =
                new Report(42, "Test report", "Description", List.of(), List.of(), "single", 99);
        ReportFill reportFill = new ReportFill(1, Map.of("dataInicio", "2024-01-01"), report, 7);

        ReportFillService reportFillService = mock(ReportFillService.class);
        when(reportFillService.createReportFill(anyLong(), anyMap())).thenReturn(reportFill);

        ResponseEntity<RestReportFill> response =
                delegate(reportFillService, true).createReportFill(request());

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("api/v2/report_fill/1/pdf", response.getBody().getUri().toString());
        assertFalse(response.getBody().getUri().toString().contains("DigitalMediaController"));
    }

    @Test
    void createReportFill_returnsTheReasonOfAFailure() throws Exception {
        ReportFillService reportFillService = mock(ReportFillService.class);
        when(reportFillService.createReportFill(anyLong(), anyMap()))
                .thenThrow(new ReportException("Modelo de relatório não encontrado."));

        ResponseEntity<RestReportFill> response =
                delegate(reportFillService, true).createReportFill(request());

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    void endpointsAreForbiddenWithoutTheReportsPermission() {
        ReportFillService reportFillService = mock(ReportFillService.class);
        ReportFillApiDelegateImpl delegate = delegate(reportFillService, false);

        assertEquals(HttpStatus.FORBIDDEN, delegate.createReportFill(request()).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, delegate.downloadReportFill(1L).getStatusCode());

        verifyNoInteractions(reportFillService);
    }

    @Test
    void downloadReportFill_servesThePdfAsAnAttachment() throws Exception {
        ReportFillService reportFillService = mock(ReportFillService.class);
        when(reportFillService.getReportFillPdf(5L)).thenReturn(Optional.of(new byte[] {37, 80}));

        ResponseEntity<Resource> response =
                delegate(reportFillService, true).downloadReportFill(5L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(MediaType.APPLICATION_PDF, response.getHeaders().getContentType());
        assertTrue(response.getHeaders().getContentDisposition().isAttachment());
        assertEquals("no-store", response.getHeaders().getCacheControl());
    }

    @Test
    void downloadReportFill_isNotFoundForFillsOfOtherLibraries() throws Exception {
        ReportFillService reportFillService = mock(ReportFillService.class);
        when(reportFillService.getReportFillPdf(5L)).thenReturn(Optional.empty());

        assertEquals(
                HttpStatus.NOT_FOUND,
                delegate(reportFillService, true).downloadReportFill(5L).getStatusCode());
    }
}
